package com.xjy.ai.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.client.ModelCallException;
import com.xjy.ai.mapper.AiCallLogMapper;
import com.xjy.ai.model.AiCallLog;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.service.JobFamilyService;
import com.xjy.ai.service.JobTextCompressor;
import com.xjy.ai.service.ModelRouteService;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.ai.service.RuleBasedTaggingClassifier;
import com.xjy.ai.service.SkillExtractService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.mq.ReliableConsumer;
import com.xjy.web.ApiException;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;

/**
 * 异步打标消费者：消费 ai-tagging-task，执行技能抽取映射、AI 协同岗位打标（含子类）、
 * 软数智云企业打标（企业级，按 company.id 去重）、岗位族归类打标，成功结果经
 * ai-tagging-result 回发 data-service（跨库回写由回执承载）。
 * 消费幂等（业务键 Redis setnx）+ 重试 + 死信；AI 调用失败显式抛出并把诊断
 * （请求摘要/耗时/模型/错误码）落 ai_call_log，不伪造成功结果（AC-84）。
 * 提示词在模型调用实现层代码配置（spec §9），无界面维护。
 * Implements: spec.md#REQ-56、AC-57、AC-84、INV-09；plan.md#1.2 UH-05/UH-18；
 * plan.md#4.4 ai-tagging-task/result；db-design.md#TABLE-11 ai_call_log。
 */
@Service
public class TaggingConsumer {

    private static final Logger log = LoggerFactory.getLogger(TaggingConsumer.class);
    private static final int MAX_ATTEMPTS = 3;
    /** 单批次内并发处理岗位/企业的线程数：技能抽取按小批并发，AI 协同/岗位族按规则优先。 */
    private static final int TAG_WORKER_THREADS = 6;
    /** 技能抽取批量大小：一次请求处理 6 条岗位，降低重复系统提示词与调用开销。 */
    private static final int SKILL_BATCH_SIZE = 6;
    /** 技能抽取发送的 JD 最大字符数（压缩后）。 */
    private static final int SKILL_JD_MAX_CHARS = 700;
    /** AI 协同/岗位族判定发送的 JD 最大字符数（压缩后）。 */
    private static final int JUDGE_JD_MAX_CHARS = 500;
    private static final Set<String> AI_COLLAB_SUBTYPES = Set.of("AI_APP_DEV", "AI_TEST_OPS");
    private static final String CALL_SUCCESS = "SUCCESS";
    private static final String CALL_FAILURE = "FAILURE";
    private static final int DIGEST_MAX_LENGTH = 500;
    private static final int ERROR_MESSAGE_MAX_LENGTH = 1000;

    private final ObjectMapper objectMapper;
    private final ModelRouteService modelRouteService;
    private final QuotaGuard quotaGuard;
    private final SkillExtractService skillExtractService;
    private final JobFamilyService jobFamilyService;
    private final AiCallLogMapper aiCallLogMapper;
    private final MessagePublisher messagePublisher;
    private final ObjectProvider<TaggingModelClient> modelClientProvider;
    private final ReliableConsumer reliableConsumer;
    private final Clock clock;
    private final ExecutorService tagWorkers;

    public TaggingConsumer(ObjectMapper objectMapper, ModelRouteService modelRouteService,
                           QuotaGuard quotaGuard, SkillExtractService skillExtractService,
                           JobFamilyService jobFamilyService, AiCallLogMapper aiCallLogMapper,
                           MessagePublisher messagePublisher, IdempotentGuard idempotentGuard,
                           ObjectProvider<TaggingModelClient> modelClientProvider, Clock clock) {
        this.objectMapper = objectMapper;
        this.modelRouteService = modelRouteService;
        this.quotaGuard = quotaGuard;
        this.skillExtractService = skillExtractService;
        this.jobFamilyService = jobFamilyService;
        this.aiCallLogMapper = aiCallLogMapper;
        this.messagePublisher = messagePublisher;
        this.modelClientProvider = modelClientProvider;
        this.reliableConsumer =
                new ReliableConsumer(idempotentGuard, messagePublisher, MAX_ATTEMPTS);
        this.clock = clock;
        this.tagWorkers = Executors.newFixedThreadPool(TAG_WORKER_THREADS, runnable -> {
            Thread thread = new Thread(runnable, "ai-tagging-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    @PreDestroy
    void shutdownWorkers() {
        tagWorkers.shutdownNow();
    }

    /** MQ 入口：解析任务消息并按批次业务键幂等消费；重试耗尽后回发失败回执便于人工重试。 */
    public void consume(String payload) {
        TaggingTaskMessage message = parse(payload);
        try {
            reliableConsumer.consume(MqTopic.AI_TAGGING_TASK, message.businessKey(), payload,
                    ignored -> handle(message));
        } catch (RuntimeException ex) {
            publishFailure(message, ex);
            throw ex;
        }
    }

    /** 打标最终失败：回发 FAILED 回执（不回发成功结果），data-service 据此把任务置为“失败”并可重试。 */
    private void publishFailure(TaggingTaskMessage message, RuntimeException cause) {
        String businessKey;
        try {
            businessKey = message.businessKey();
        } catch (RuntimeException ex) {
            return;
        }
        List<TaggingRecordResult> records = message.records() == null ? List.of()
                : message.records().stream()
                        .filter(record -> record != null && record.recordId() > 0)
                        .map(record -> new TaggingRecordResult(record.recordId(), null, 0, null,
                                null, null))
                        .toList();
        TaggingResultMessage failure = new TaggingResultMessage(message.taskCode(), "FAILED",
                records, List.of(), rootMessage(cause), businessKey);
        try {
            messagePublisher.publish(MqTopic.AI_TAGGING_RESULT, businessKey,
                    objectMapper.writeValueAsString(failure));
        } catch (JsonProcessingException | RuntimeException publishError) {
            log.error("打标失败回执发送失败 businessKey={}", businessKey, publishError);
        }
    }

    /** 取最内层异常信息作为失败原因（外层多为“AI 打标调用失败”包装，诊断需保留根因）。 */
    private static String rootMessage(RuntimeException ex) {
        Throwable root = ex;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        String message = root.getMessage() == null ? ex.getMessage() : root.getMessage();
        return truncate(message, ERROR_MESSAGE_MAX_LENGTH);
    }

    private TaggingTaskMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("打标任务消息为空");
        }
        try {
            return objectMapper.readValue(payload, TaggingTaskMessage.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("打标任务消息解析失败：" + ex.getOriginalMessage(), ex);
        }
    }

    private void handle(TaggingTaskMessage message) {
        if (message.records() == null || message.records().isEmpty()) {
            throw new IllegalArgumentException(
                    "打标任务消息缺少待打标记录：" + message.businessKey());
        }
        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new IllegalStateException("未配置可用的 AI 模型，打标任务无法执行："
                    + message.businessKey());
        }
        long modelId = selected;
        TaggingModelClient client = requireModelClient();
        String businessKey = message.businessKey();
        List<TaggingRecord> recordList = message.records();
        recordList.forEach(record -> validate(record, businessKey));

        // 技能抽取按 6 条一批并发；AI 协同/岗位族先走规则，未命中再调用模型。
        List<Future<List<TaggingRecordResult>>> batchFutures = new ArrayList<>();
        for (int start = 0; start < recordList.size(); start += SKILL_BATCH_SIZE) {
            List<TaggingRecord> batch = recordList.subList(start,
                    Math.min(start + SKILL_BATCH_SIZE, recordList.size()));
            batchFutures.add(tagWorkers.submit(
                    () -> tagBatch(client, modelId, businessKey, batch)));
        }
        Map<Long, TaggingRecord> companySources = new LinkedHashMap<>();
        for (TaggingRecord record : recordList) {
            if (record.companyId() != null && record.companyName() != null
                    && !record.companyName().isBlank()) {
                companySources.putIfAbsent(record.companyId(), record);
            }
        }
        List<Future<CompanyTagResult>> companyFutures = new ArrayList<>(companySources.size());
        for (TaggingRecord record : companySources.values()) {
            companyFutures.add(tagWorkers.submit(() -> tagCompany(client, modelId, businessKey,
                    record.companyId(), record.companyName())));
        }

        List<TaggingRecordResult> records = new ArrayList<>(recordList.size());
        for (List<TaggingRecordResult> batch : awaitAll(batchFutures, businessKey)) {
            records.addAll(batch);
        }
        List<CompanyTagResult> companies = awaitAll(companyFutures, businessKey);
        publishResult(businessKey, message.taskCode(), records, companies);
    }

    /** 按提交顺序等待并发结果；任一失败则取消其余任务并显式抛出根因。 */
    private static <T> List<T> awaitAll(List<Future<T>> futures, String businessKey) {
        List<T> results = new ArrayList<>(futures.size());
        try {
            for (Future<T> future : futures) {
                results.add(future.get());
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            futures.forEach(future -> future.cancel(true));
            throw new IllegalStateException("打标任务被中断：" + businessKey, ex);
        } catch (ExecutionException ex) {
            futures.forEach(future -> future.cancel(true));
            Throwable cause = ex.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            throw new IllegalStateException("打标任务执行失败：" + businessKey, cause);
        }
        return results;
    }

    /** 处理一批岗位：一次批量技能抽取 + 逐条规则优先的 AI 协同/岗位族判定。 */
    private List<TaggingRecordResult> tagBatch(TaggingModelClient client, long modelId,
                                               String businessKey,
                                               List<TaggingRecord> batch) {
        List<TaggingModelClient.JobInput> inputs = batch.stream()
                .map(record -> new TaggingModelClient.JobInput(record.recordId(),
                        record.jobName(),
                        JobTextCompressor.compress(record.jobDescription(), SKILL_JD_MAX_CHARS)))
                .toList();
        List<TaggingModelClient.BatchSkillExtraction> skillItems =
                callModel(modelId, "SKILL_EXTRACT_BATCH", businessKey,
                        "batchSize=" + batch.size(),
                        () -> skillExtractService.extractBatch(modelId, inputs));
        Map<Long, TaggingModelClient.BatchSkillExtraction> skillsById = new LinkedHashMap<>();
        for (TaggingModelClient.BatchSkillExtraction item : skillItems) {
            skillsById.put(item.recordId(), item);
        }

        List<TaggingRecordResult> results = new ArrayList<>(batch.size());
        for (TaggingRecord record : batch) {
            TaggingModelClient.BatchSkillExtraction skills = skillsById.get(record.recordId());
            if (skills == null) {
                throw new IllegalStateException(
                        "批量技能抽取缺少记录结果：recordId=" + record.recordId());
            }
            String judgeText = JobTextCompressor.compress(record.jobDescription(),
                    JUDGE_JD_MAX_CHARS);
            TaggingModelClient.AiCollabTagging collab = judgeAiCollab(client, modelId,
                    businessKey, record, judgeText);
            String jobFamily = judgeJobFamily(client, modelId, businessKey, record, judgeText);
            results.add(new TaggingRecordResult(record.recordId(),
                    new SkillTags(skills.skills(), skills.tools(), skills.engineeringAbilities()),
                    collab.aiCollab() ? 1 : 0, normalizeSubtype(collab, businessKey),
                    jobFamily, skills.confidence()));
        }
        return results;
    }

    /** AI 协同：规则能判定则直接使用，避免逐条模型调用；规则未覆盖时回退模型。 */
    private TaggingModelClient.AiCollabTagging judgeAiCollab(TaggingModelClient client,
                                                             long modelId, String businessKey,
                                                             TaggingRecord record,
                                                             String judgeText) {
        RuleBasedTaggingClassifier.AiCollabDecision decision =
                RuleBasedTaggingClassifier.aiCollab(record.jobName(), judgeText);
        if (decision.decided()) {
            return new TaggingModelClient.AiCollabTagging(decision.aiCollab(),
                    decision.subtype());
        }
        return callModel(modelId, "AI_COLLAB", businessKey, digest(record, null),
                () -> client.tagAiCollab(modelId, record.jobName(), judgeText));
    }

    /** 岗位族：规则命中直接使用（含非计算机 null），未命中再调用模型。 */
    private String judgeJobFamily(TaggingModelClient client, long modelId, String businessKey,
                                  TaggingRecord record, String judgeText) {
        RuleBasedTaggingClassifier.FamilyDecision decision =
                RuleBasedTaggingClassifier.jobFamily(record.jobName(), judgeText);
        if (decision.decided()) {
            return decision.family();
        }
        return callModel(modelId, "FAMILY_CLASSIFY", businessKey, digest(record, null),
                () -> jobFamilyService.classify(modelId, record.jobName(), judgeText));
    }

    private CompanyTagResult tagCompany(TaggingModelClient client, long modelId,
                                        String businessKey, long companyId, String companyName) {
        String requestDigest = "companyId=" + companyId + ", companyName=" + companyName;
        TaggingModelClient.SoftCloudTagging tag = callModel(modelId, "SOFT_CLOUD", businessKey,
                requestDigest,
                () -> client.tagSoftDigitalCloud(modelId, companyId, companyName));
        if (tag.aiFlag() != 0 && tag.aiFlag() != 1) {
            throw new IllegalStateException("软数智云企业标记非法（仅 0/1）：" + tag.aiFlag()
                    + "，companyId=" + companyId + "，批次=" + businessKey);
        }
        return new CompanyTagResult(companyId, companyName, tag.aiFlag());
    }

    /**
     * 单次模型调用：调用前校验非核心任务配额，调用后记用量与路由结果；
     * 失败落诊断（请求摘要/耗时/模型/错误码）并显式抛出，不返回伪造结果。
     */
    private <T> T callModel(long modelId, String taskType, String businessKey,
                            String requestDigest,
                            Supplier<TaggingModelClient.CallResult<T>> invocation) {
        quotaGuard.checkAllowed(AiTaskKind.SKILL_TAGGING, modelId);
        long start = clock.millis();
        TaggingModelClient.CallResult<T> result;
        try {
            result = invocation.get();
        } catch (RuntimeException ex) {
            long duration = clock.millis() - start;
            modelRouteService.recordResult(modelId, false, duration);
            saveDiagnostic(taskType, businessKey, modelId, requestDigest, duration,
                    CALL_FAILURE, errorCodeOf(ex), ex.getMessage(), ex);
            throw new IllegalStateException("AI 打标调用失败 taskType=" + taskType
                    + ", bizRef=" + businessKey, ex);
        }
        long duration = clock.millis() - start;
        saveDiagnostic(taskType, businessKey, modelId, requestDigest, duration,
                CALL_SUCCESS, null, null, null);
        if (result.tokenUsage() > 0) {
            quotaGuard.recordUsage(modelId, result.tokenUsage());
        }
        modelRouteService.recordResult(modelId, true, duration);
        return result.value();
    }

    private void saveDiagnostic(String taskType, String businessKey, long modelId,
                                String requestDigest, long duration, String callStatus,
                                String errorCode, String errorMessage, RuntimeException cause) {
        AiCallLog log = new AiCallLog();
        log.setTaskType(taskType);
        log.setBizRef(businessKey);
        log.setModelId(modelId);
        log.setRequestDigest(truncate(requestDigest, DIGEST_MAX_LENGTH));
        log.setDurationMs(Math.toIntExact(duration));
        log.setCallStatus(callStatus);
        log.setErrorCode(errorCode);
        log.setErrorMessage(truncate(errorMessage, ERROR_MESSAGE_MAX_LENGTH));
        try {
            aiCallLogMapper.insert(log);
        } catch (RuntimeException logFailure) {
            if (cause == null) {
                throw logFailure;
            }
            cause.addSuppressed(logFailure);
        }
    }

    private void publishResult(String businessKey, String taskCode,
                               List<TaggingRecordResult> records,
                               Iterable<CompanyTagResult> companies) {
        TaggingResultMessage message = new TaggingResultMessage(taskCode, "COMPLETED",
                List.copyOf(records), toList(companies), null, businessKey);
        try {
            messagePublisher.publish(MqTopic.AI_TAGGING_RESULT, businessKey,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("打标结果序列化失败：" + businessKey, ex);
        }
    }

    private static List<CompanyTagResult> toList(Iterable<CompanyTagResult> companies) {
        List<CompanyTagResult> list = new ArrayList<>();
        companies.forEach(list::add);
        return List.copyOf(list);
    }

    private static void validate(TaggingRecord record, String businessKey) {
        if (record == null || record.recordId() <= 0) {
            throw new IllegalArgumentException("打标任务记录主键缺失：" + businessKey);
        }
        if (record.jobName() == null || record.jobName().isBlank()) {
            throw new IllegalArgumentException(
                    "打标任务记录缺少岗位名称：recordId=" + record.recordId());
        }
    }

    private static String normalizeSubtype(TaggingModelClient.AiCollabTagging tag,
                                           String businessKey) {
        if (!tag.aiCollab()) {
            return null;
        }
        if (tag.subtype() == null || !AI_COLLAB_SUBTYPES.contains(tag.subtype())) {
            throw new IllegalStateException("AI 协同子类非法（仅 AI_APP_DEV/AI_TEST_OPS）："
                    + tag.subtype() + "，批次=" + businessKey);
        }
        return tag.subtype();
    }

    private TaggingModelClient requireModelClient() {
        TaggingModelClient client = modelClientProvider.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("AI 模型客户端未接入，打标任务无法执行");
        }
        return client;
    }

    private static String digest(TaggingRecord record, String extra) {
        String jd = record.jobDescription() == null ? "" : record.jobDescription();
        String base = "recordId=" + record.recordId() + ", jobName=" + record.jobName()
                + ", jdLength=" + jd.length();
        return extra == null ? base : base + ", " + extra;
    }

    private static String errorCodeOf(RuntimeException ex) {
        if (ex instanceof ModelCallException modelCallException) {
            return modelCallException.getErrorCode();
        }
        return ex instanceof ApiException apiException
                ? apiException.getErrorCode().getCode() : "AI_CALL_FAILED";
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    /** 打标任务消息（批次 businessKey=taskCode#taskId；手工补录按首条记录主键 MANUAL-{recordId}）。 */
    public record TaggingTaskMessage(String taskCode, Long taskId, List<TaggingRecord> records) {

        public String businessKey() {
            if (taskCode != null && !taskCode.isBlank()) {
                return taskId == null ? taskCode : taskCode + "#" + taskId;
            }
            if (records != null && !records.isEmpty() && records.get(0) != null
                    && records.get(0).recordId() > 0) {
                return "MANUAL-" + records.get(0).recordId();
            }
            throw new IllegalArgumentException("打标任务消息缺少批次业务键 taskCode/记录主键");
        }
    }

    /** 待打标岗位记录快照（ai-service 不直连 data_db，记录随任务消息下发）。 */
    public record TaggingRecord(long recordId, Long companyId, String companyName,
                                String jobName, String jobDescription) {
    }

    /** 打标结果回执（data-service 消费后回写 tagging_status/标签/企业标记）；dedupKey 与任务消息业务键一致。 */
    public record TaggingResultMessage(String taskCode, String status,
                                       List<TaggingRecordResult> records,
                                       List<CompanyTagResult> companies, String errorMessage,
                                       String dedupKey) {
    }

    public record TaggingRecordResult(long recordId, SkillTags skillTags, int aiCollabFlag,
                                      String aiCollabType, String jobFamily, String confidence) {
    }

    public record SkillTags(List<TaggingModelClient.SkillTag> skills,
                            List<TaggingModelClient.SkillTag> tools,
                            List<TaggingModelClient.SkillTag> engineeringAbilities) {
    }

    /** 软数智云企业级标记（回写 company.soft_digital_cloud_flag）。 */
    public record CompanyTagResult(long companyId, String companyName, int aiFlag) {
    }
}
