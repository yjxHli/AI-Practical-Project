package com.xjy.data.mq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.data.model.JobTagEntity;
import com.xjy.data.service.StandardTagMatcher;
import com.xjy.data.stats.DashboardCache;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.mq.ReliableConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 打标回执消费：消费 ai-tagging-result，回写岗位标注状态/岗位族/AI 协同子类/抽取标签映射/
 * 软数智云企业标记，并驱动导入任务 分析中 → 已完成/失败。
 * 完成前数据不计岗位族/AI 协同/有效职位统计（INV-09，AC-85：仍计入岗位需求总量）；
 * 抽取标签只增保留并自动映射（INV-03）；子类与企业标记无人工写入口（INV-04）。
 * 消费按批次业务键幂等（UH-18），单条标签写入幂等可重试。
 * Implements: spec.md#REQ-56、AC-57、AC-85、INV-03/04/09；plan.md#5.2 ③；db-design.md#TABLE-16~21。
 */
@Service
public class TaggingResultConsumer {

    private static final Logger log = LoggerFactory.getLogger(TaggingResultConsumer.class);
    private static final int MAX_ATTEMPTS = 3;
    static final String STATUS_COMPLETED = "COMPLETED";
    static final String STATUS_FAILED = "FAILED";
    private static final String TAG_SOURCE_EXTRACTED = "EXTRACTED";
    private static final String TAG_TYPE_SKILL = "技能";
    private static final String TAG_TYPE_TOOL = "工具";
    private static final String TAG_TYPE_ENGINEERING = "工程能力";
    private static final Set<String> AI_COLLAB_SUBTYPES = Set.of("AI_APP_DEV", "AI_TEST_OPS");
    private static final Set<String> JOB_FAMILIES =
            Set.of("SOFTWARE_RD", "DATA_AI", "TEST_OPS", "PRODUCT_DESIGN");
    private static final String DEFAULT_FAILURE_MESSAGE = "AI 打标失败";

    private final ObjectMapper objectMapper;
    private final TaggingResultMapper taggingResultMapper;
    private final ImportTaskMapper importTaskMapper;
    private final StandardTagMatcher standardTagMatcher;
    private final ReliableConsumer reliableConsumer;
    private final DashboardCache dashboardCache;
    private final Clock clock;

    @Autowired
    public TaggingResultConsumer(ObjectMapper objectMapper, TaggingResultMapper taggingResultMapper,
                                 ImportTaskMapper importTaskMapper,
                                 StandardTagMatcher standardTagMatcher,
                                 MessagePublisher messagePublisher,
                                 IdempotentGuard idempotentGuard,
                                 DashboardCache dashboardCache, Clock clock) {
        this.objectMapper = objectMapper;
        this.taggingResultMapper = taggingResultMapper;
        this.importTaskMapper = importTaskMapper;
        this.standardTagMatcher = standardTagMatcher;
        this.reliableConsumer =
                new ReliableConsumer(idempotentGuard, messagePublisher, MAX_ATTEMPTS);
        this.dashboardCache = dashboardCache;
        this.clock = clock;
    }

    /** MQ 入口：解析回执并按批次业务键幂等消费。 */
    public void consume(String payload) {
        TaggingResultMessage message = parse(payload);
        reliableConsumer.consume(MqTopic.AI_TAGGING_RESULT, message.businessKey(), payload,
                ignored -> handle(message));
    }

    private TaggingResultMessage parse(String payload) {
        if (payload == null || payload.isBlank()) {
            throw new IllegalArgumentException("打标回执消息为空");
        }
        try {
            return objectMapper.readValue(payload, TaggingResultMessage.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("打标回执消息解析失败：" + ex.getOriginalMessage(), ex);
        }
    }

    private void handle(TaggingResultMessage message) {
        if (STATUS_COMPLETED.equals(message.status())) {
            TaggingMetrics metrics = apply(message);
            // 打标完成立即失效看板缓存，避免统计最长延迟 60 秒才更新。
            dashboardCache.invalidate();
            log.info("打标回执落位完成 taskCode={}, metrics={}", message.businessKey(), metrics);
            return;
        }
        if (STATUS_FAILED.equals(message.status())) {
            markFailed(message);
            dashboardCache.invalidate();
            return;
        }
        throw new IllegalArgumentException("打标回执状态非法：" + message.status());
    }

    /** 成功回执落位；返回本批次分析指标（识别/新增技能标签、识别/新增岗位族、平均置信度）。 */
    TaggingMetrics apply(TaggingResultMessage message) {
        List<RecordResult> records = requireRecords(message);
        Set<String> recognizedTags = new LinkedHashSet<>();
        Set<String> newTags = new LinkedHashSet<>();
        Set<String> recognizedFamilies = new LinkedHashSet<>();
        List<BigDecimal> confidences = new ArrayList<>();
        int newFamilies = 0;
        List<TaggingResultMapper.StdTagRow> loadedTags =
                taggingResultMapper.listActiveStdTags();
        List<TaggingResultMapper.StdTagRow> stdTags =
                loadedTags == null ? List.of() : loadedTags;

        for (RecordResult record : records) {
            TaggingResultMapper.JobRow job = taggingResultMapper.findJob(record.recordId());
            if (job == null) {
                throw new IllegalStateException("打标回执岗位记录不存在：" + record.recordId());
            }
            String jobFamily = requireJobFamily(record.jobFamily(), record.recordId());
            String aiCollabType = requireAiCollabType(record.aiCollabFlag(),
                    record.aiCollabType(), record.recordId());

            applyTags(record.recordId(), record.skillTags(), recognizedTags, newTags, stdTags);

            taggingResultMapper.markCompleted(record.recordId(), jobFamily,
                    record.aiCollabFlag(), aiCollabType);

            if (jobFamily != null) {
                recognizedFamilies.add(jobFamily);
                if (job.jobFamily() == null || job.jobFamily().isBlank()) {
                    newFamilies++;
                }
            }
            BigDecimal confidence = parseConfidence(record.confidence(), record.recordId());
            if (confidence != null) {
                confidences.add(confidence);
            }
        }

        applyCompanyFlags(message.companies());

        if (hasText(message.taskCode())) {
            importTaskMapper.markTaggingCompleted(message.taskCode(), LocalDateTime.now(clock));
        }
        return new TaggingMetrics(recognizedTags.size(), newTags.size(),
                recognizedFamilies.size(), newFamilies, averageConfidence(confidences));
    }

    private void applyTags(long jobId, SkillTags skillTags, Set<String> recognizedTags,
                           Set<String> newTags, List<TaggingResultMapper.StdTagRow> stdTags) {
        if (skillTags == null) {
            return;
        }
        appendTags(jobId, skillTags.skills(), TAG_TYPE_SKILL, recognizedTags, newTags, stdTags);
        appendTags(jobId, skillTags.tools(), TAG_TYPE_TOOL, recognizedTags, newTags, stdTags);
        appendTags(jobId, skillTags.engineeringAbilities(), TAG_TYPE_ENGINEERING,
                recognizedTags, newTags, stdTags);
    }

    private void appendTags(long jobId, List<TagItem> tags, String tagType,
                            Set<String> recognizedTags, Set<String> newTags,
                            List<TaggingResultMapper.StdTagRow> stdTags) {
        if (tags == null) {
            return;
        }
        for (TagItem raw : tags) {
            if (raw == null || raw.name() == null || raw.name().isBlank()) {
                continue;
            }
            String tagName = raw.name().trim();
            int aiSignal = normalizeAiSignal(raw.aiSignal(), jobId, tagName);
            String key = tagType + "|" + tagName;
            recognizedTags.add(key);
            if (taggingResultMapper.countExtractedTag(jobId, tagName, tagType) > 0) {
                continue;
            }
            JobTagEntity tag = new JobTagEntity(jobId, tagName, tagType, TAG_SOURCE_EXTRACTED,
                    trimToNull(raw.evidence()), aiSignal);
            taggingResultMapper.insertJobTag(tag);
            if (tag.getId() == null) {
                throw new IllegalStateException("岗位标签主键未生成：jobId=" + jobId
                        + ", tagName=" + tagName);
            }
            Long stdTagId = taggingResultMapper.findStdTagId(tagName, tagType);
            String mapMethod = "AI";
            if (stdTagId == null) {
                StandardTagMatcher.Match match = standardTagMatcher.match(tagName, tagType, stdTags);
                if (match != null) {
                    stdTagId = match.stdTagId();
                    mapMethod = match.method();
                }
            }
            taggingResultMapper.insertTagMapping(tag.getId(), stdTagId,
                    stdTagId == null ? "UNMAPPED" : "MAPPED", mapMethod);
            if (stdTagId == null) {
                newTags.add(key);
            }
        }
    }

    private void applyCompanyFlags(List<CompanyResult> companies) {
        if (companies == null) {
            return;
        }
        for (CompanyResult company : companies) {
            if (company.aiFlag() != 0 && company.aiFlag() != 1) {
                throw new IllegalArgumentException("软数智云企业标记非法（仅 0/1）："
                        + company.aiFlag() + ", companyId=" + company.companyId());
            }
            taggingResultMapper.updateSoftDigitalCloudFlag(company.companyId(), company.aiFlag());
        }
    }

    private void markFailed(TaggingResultMessage message) {
        if (message.records() != null) {
            for (RecordResult record : message.records()) {
                if (record != null && record.recordId() > 0) {
                    taggingResultMapper.markFailed(record.recordId());
                }
            }
        }
        if (hasText(message.taskCode())) {
            String errorMessage = hasText(message.errorMessage())
                    ? message.errorMessage() : DEFAULT_FAILURE_MESSAGE;
            importTaskMapper.markTaggingFailed(message.taskCode(), errorMessage,
                    LocalDateTime.now(clock));
        }
    }

    private static List<RecordResult> requireRecords(TaggingResultMessage message) {
        if (message.records() == null || message.records().isEmpty()) {
            throw new IllegalArgumentException("打标回执缺少岗位记录");
        }
        return message.records();
    }

    private static String requireJobFamily(String jobFamily, long recordId) {
        if (jobFamily == null || jobFamily.isBlank()) {
            return null;
        }
        String normalized = jobFamily.trim();
        if (!JOB_FAMILIES.contains(normalized)) {
            throw new IllegalArgumentException("岗位族编码非法（仅 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN）："
                    + jobFamily + ", recordId=" + recordId);
        }
        return normalized;
    }

    private static String requireAiCollabType(int aiCollabFlag, String aiCollabType,
                                              long recordId) {
        if (aiCollabFlag == 0) {
            return null;
        }
        if (aiCollabFlag != 1) {
            throw new IllegalArgumentException("AI 协同标记非法（仅 0/1）：" + aiCollabFlag
                    + ", recordId=" + recordId);
        }
        if (aiCollabType == null || !AI_COLLAB_SUBTYPES.contains(aiCollabType)) {
            throw new IllegalArgumentException("AI 协同子类非法（仅 AI_APP_DEV/AI_TEST_OPS）："
                    + aiCollabType + ", recordId=" + recordId);
        }
        return aiCollabType;
    }

    private static BigDecimal parseConfidence(String raw, long recordId) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.endsWith("%")) {
            value = value.substring(0, value.length() - 1).trim();
        }
        BigDecimal confidence;
        try {
            confidence = new BigDecimal(value);
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("分析置信度无法解析：" + raw
                    + ", recordId=" + recordId, ex);
        }
        if (confidence.compareTo(BigDecimal.ZERO) < 0
                || confidence.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException("分析置信度超出 0~100：" + raw
                    + ", recordId=" + recordId);
        }
        return confidence;
    }

    private static BigDecimal averageConfidence(List<BigDecimal> confidences) {
        if (confidences.isEmpty()) {
            return null;
        }
        BigDecimal sum = confidences.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return sum.divide(BigDecimal.valueOf(confidences.size()), 1, RoundingMode.HALF_UP);
    }

    /** AI 相关信号仅允许 0/1；旧版回执缺省按 0 处理，非法值显式失败。 */
    private static int normalizeAiSignal(Integer aiSignal, long jobId, String tagName) {
        if (aiSignal == null) {
            return 0;
        }
        if (aiSignal != 0 && aiSignal != 1) {
            throw new IllegalArgumentException("AI 相关信号非法（仅 0/1）：" + aiSignal
                    + ", jobId=" + jobId + ", tagName=" + tagName);
        }
        return aiSignal;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** 打标回执消息（与 ai-service 的 ai-tagging-result 契约一致）；dedupKey 与任务消息业务键一致。 */
    public record TaggingResultMessage(String taskCode, String status,
                                       List<RecordResult> records,
                                       List<CompanyResult> companies, String errorMessage,
                                       String dedupKey) {

        public String businessKey() {
            if (dedupKey != null && !dedupKey.isBlank()) {
                return dedupKey;
            }
            if (taskCode != null && !taskCode.isBlank()) {
                return taskCode;
            }
            if (records != null && !records.isEmpty() && records.get(0) != null) {
                return "MANUAL-" + records.get(0).recordId();
            }
            throw new IllegalArgumentException("打标回执缺少批次业务键 dedupKey/taskCode/记录主键");
        }
    }

    public record RecordResult(long recordId, SkillTags skillTags, int aiCollabFlag,
                               String aiCollabType, String jobFamily, String confidence) {
    }

    public record SkillTags(List<TagItem> skills, List<TagItem> tools,
                            List<TagItem> engineeringAbilities) {
    }

    /** 抽取标签：name 为标签名，evidence 为 JD 原文依据，aiSignal 为 AI 相关信号（0/1）。 */
    public record TagItem(String name, String evidence, Integer aiSignal) {
    }

    public record CompanyResult(long companyId, String companyName, int aiFlag) {
    }

    /** 分析指标：识别/新增技能标签数、识别/新增岗位族数、平均置信度（无置信度时为 null）。 */
    public record TaggingMetrics(int recognizedSkillTagCount, int newSkillTagCount,
                                 int recognizedJobFamilyCount, int newJobFamilyCount,
                                 BigDecimal averageConfidencePct) {
    }
}
