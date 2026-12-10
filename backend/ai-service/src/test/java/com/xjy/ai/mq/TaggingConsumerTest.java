package com.xjy.ai.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.AiCallLogMapper;
import com.xjy.ai.model.AiCallLog;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.service.JobFamilyService;
import com.xjy.ai.service.ModelRouteService;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.ai.service.SkillExtractService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 四类打标消费者测试（T115）。
 * Implements: spec.md#REQ-56、AC-57、AC-84、INV-09；plan.md#1.2 UH-05/UH-18；
 * db-design.md#TABLE-11 ai_call_log。
 */
class TaggingConsumerTest {

    private static final long MODEL_ID = 1L;
    private static final String TASK_CODE = "IMP-20261128-001";
    private static final String JOB_NAME = "Java 开发工程师";
    private static final String JD = "负责后端服务开发，使用 AI 辅助编码工具。";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ModelRouteService modelRouteService = mock(ModelRouteService.class);
    private final QuotaGuard quotaGuard = mock(QuotaGuard.class);
    private final AiCallLogMapper aiCallLogMapper = mock(AiCallLogMapper.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);
    private final TaggingModelClient modelClient = mock(TaggingModelClient.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<TaggingModelClient> modelClientProvider =
            mock(ObjectProvider.class);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-28T02:00:00Z"), ZoneId.of("Asia/Shanghai"));

    private TaggingConsumer consumer;

    @BeforeEach
    void setUp() {
        when(modelClientProvider.getIfAvailable()).thenReturn(modelClient);
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true);
        when(modelRouteService.selectModel()).thenReturn(MODEL_ID);
        SkillExtractService skillExtractService = new SkillExtractService(modelClientProvider);
        JobFamilyService jobFamilyService = new JobFamilyService(modelClientProvider);
        consumer = new TaggingConsumer(objectMapper, modelRouteService, quotaGuard,
                skillExtractService, jobFamilyService, aiCallLogMapper, messagePublisher,
                idempotentGuard, modelClientProvider, clock);
    }

    @Test
    @DisplayName("AC-57 四类打标：技能/协同/软数智云/岗位族结果经 ai-tagging-result 回发")
    void ac57_fourTaggingTypes_produceCompleteResult() throws Exception {
        stubSkill(120L);
        stubCollab(true, "AI_APP_DEV", 30L);
        stubFamily("软件研发", 15L);
        stubSoftCloud(10L, "南京云创", 1, 20L);

        consumer.consume(payload(TASK_CODE, record(101L, 10L, "南京云创")));

        JsonNode result = captureResult(TASK_CODE);
        assertThat(result.get("status").asText()).isEqualTo("COMPLETED");
        JsonNode first = result.get("records").get(0);
        assertThat(first.get("recordId").asLong()).isEqualTo(101L);
        assertThat(first.get("skillTags").get("skills").get(0).get("name").asText())
                .isEqualTo("Java");
        assertThat(first.get("skillTags").get("skills").get(0).get("evidence").asText())
                .isEqualTo("负责后端开发");
        assertThat(first.get("skillTags").get("skills").get(0).get("aiSignal").asInt()).isZero();
        assertThat(first.get("skillTags").get("tools").get(0).get("name").asText())
                .isEqualTo("Git");
        assertThat(first.get("skillTags").get("engineeringAbilities").get(0).get("name").asText())
                .isEqualTo("代码评审");
        assertThat(first.get("aiCollabFlag").asInt()).isEqualTo(1);
        assertThat(first.get("aiCollabType").asText()).isEqualTo("AI_APP_DEV");
        assertThat(first.get("jobFamily").asText()).isEqualTo("SOFTWARE_RD");
        assertThat(first.get("confidence").asText()).isEqualTo("92%");
        assertThat(result.get("companies").get(0).get("companyId").asLong()).isEqualTo(10L);
        assertThat(result.get("companies").get(0).get("aiFlag").asInt()).isEqualTo(1);

        verify(quotaGuard, times(3)).checkAllowed(eq(AiTaskKind.SKILL_TAGGING), eq(MODEL_ID));
        verify(quotaGuard).recordUsage(MODEL_ID, 120L);
        verify(modelRouteService, atLeastOnce()).recordResult(eq(MODEL_ID), eq(true), anyLong());
        verify(aiCallLogMapper, times(3)).insert(any(AiCallLog.class));
    }

    @ParameterizedTest(name = "模型输出={0}/{1} 被规则预判覆盖 → 标记={2}, 落库子类={3}")
    @MethodSource("aiCollabCases")
    @DisplayName("AC-57 AI 协同规则预判：含 AI 关键词判为协同（AI_APP_DEV）")
    void ac57_aiCollabSubtype_outputsSubclassOrNull(boolean collab, String subtype,
                                                    int expectedFlag, String expectedType)
            throws Exception {
        stubSkill(10L);
        stubCollab(collab, subtype, 10L);
        stubFamily("软件研发", 10L);
        stubSoftCloud(10L, "南京云创", 0, 10L);

        consumer.consume(payload(TASK_CODE, record(101L, 10L, "南京云创")));

        JsonNode first = captureResult(TASK_CODE).get("records").get(0);
        assertThat(first.get("aiCollabFlag").asInt()).isEqualTo(expectedFlag);
        if (expectedType == null) {
            assertThat(first.get("aiCollabType").isNull()).isTrue();
        } else {
            assertThat(first.get("aiCollabType").asText()).isEqualTo(expectedType);
        }
    }

    @Test
    @DisplayName("AC-57 软数智云打标：企业级标记入参 {id, companyName}，同批企业仅调用一次并输出 aiFlag")
    void ac57_softDigitalCloudTag_isCompanyLevelAndDeduplicated() throws Exception {
        stubSkill(10L);
        stubCollab(false, null, 10L);
        stubFamily("软件研发", 10L);
        stubSoftCloud(10L, "南京云创", 0, 10L);

        consumer.consume(payload(TASK_CODE,
                record(101L, 10L, "南京云创"),
                record(102L, 10L, "南京云创")));

        verify(modelClient, times(1)).tagSoftDigitalCloud(MODEL_ID, 10L, "南京云创");
        JsonNode result = captureResult(TASK_CODE);
        assertThat(result.get("records")).hasSize(2);
        assertThat(result.get("companies")).hasSize(1);
        assertThat(result.get("companies").get(0).get("companyName").asText())
                .isEqualTo("南京云创");
        assertThat(result.get("companies").get(0).get("aiFlag").asInt()).isEqualTo(0);
    }

    @ParameterizedTest(name = "岗位族输出={0} → 打标={1}")
    @MethodSource("jobFamilyCases")
    @DisplayName("AC-57 岗位族归类：仅固定 4 类打标，不符合 4 类的不打岗位族标签")
    void ac57_jobFamily_onlyThreeCategoriesTagged(String family, String expectedFamily)
            throws Exception {
        stubSkill(10L);
        stubCollab(false, null, 10L);
        stubFamily(family, 10L);
        stubSoftCloud(10L, "南京云创", 0, 10L);

        consumer.consume(payload(TASK_CODE, record(101L, 10L, "南京云创")));

        JsonNode first = captureResult(TASK_CODE).get("records").get(0);
        if (expectedFamily == null) {
            assertThat(first.get("jobFamily").isNull()).isTrue();
        } else {
            assertThat(first.get("jobFamily").asText()).isEqualTo(expectedFamily);
        }
    }

    @Test
    @DisplayName("AC-84 AI 调用失败：显式失败并落诊断（请求摘要/耗时/模型/错误码），不伪造成功结果")
    void ac84_aiCallFailure_exposesDiagnosticsAndNeverPublishesFakeResult() throws Exception {
        when(modelClient.extractSkillTagsBatch(eq(MODEL_ID), anyList()))
                .thenThrow(new RuntimeException("read timed out"));

        assertThatThrownBy(() -> consumer.consume(payload(TASK_CODE, record(101L, 10L, "南京云创"))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("AI 打标调用失败")
                .hasRootCauseMessage("read timed out");

        ArgumentCaptor<AiCallLog> logCaptor = ArgumentCaptor.forClass(AiCallLog.class);
        verify(aiCallLogMapper, atLeastOnce()).insert(logCaptor.capture());
        // 岗位与企业并发处理，诊断日志落库顺序不固定，按任务类型定位技能抽取失败记录。
        AiCallLog failure = logCaptor.getAllValues().stream()
                .filter(log -> "SKILL_EXTRACT_BATCH".equals(log.getTaskType()))
                .findFirst()
                .orElseThrow();
        assertThat(failure.getTaskType()).isEqualTo("SKILL_EXTRACT_BATCH");
        assertThat(failure.getBizRef()).isEqualTo(TASK_CODE);
        assertThat(failure.getModelId()).isEqualTo(MODEL_ID);
        assertThat(failure.getRequestDigest()).contains("batchSize=1");
        assertThat(failure.getDurationMs()).isNotNull();
        assertThat(failure.getCallStatus()).isEqualTo("FAILURE");
        assertThat(failure.getErrorCode()).isEqualTo("AI_CALL_FAILED");
        assertThat(failure.getErrorMessage()).contains("read timed out");

        verify(modelRouteService, atLeastOnce()).recordResult(eq(MODEL_ID), eq(false), anyLong());
        JsonNode failureResult = captureResult(TASK_CODE);
        assertThat(failureResult.get("status").asText()).isEqualTo("FAILED");
        assertThat(failureResult.get("errorMessage").asText()).contains("read timed out");
        verify(messagePublisher, times(1))
                .publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
    }

    @Test
    @DisplayName("UH-18 同一批次回执重复投递：消费幂等，打标与结果回发仅生效 1 次")
    void uh18_duplicateBatchDelivery_onlyHandledOnce() throws Exception {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true, false);
        stubSkill(10L);
        stubCollab(false, null, 10L);
        stubFamily("软件研发", 10L);
        stubSoftCloud(10L, "南京云创", 0, 10L);
        String payload = payload(TASK_CODE, record(101L, 10L, "南京云创"));

        consumer.consume(payload);
        consumer.consume(payload);

        verify(modelClient, times(1)).extractSkillTagsBatch(eq(MODEL_ID), anyList());
        verify(messagePublisher, times(1))
                .publish(eq(MqTopic.AI_TAGGING_RESULT), eq(TASK_CODE), anyString());

        ArgumentCaptor<String> dedupKey = ArgumentCaptor.forClass(String.class);
        verify(idempotentGuard, times(2)).tryMarkProcessed(dedupKey.capture());
        assertThat(dedupKey.getAllValues())
                .containsExactly("ai-tagging-task:" + TASK_CODE, "ai-tagging-task:" + TASK_CODE);
    }

    @Test
    @DisplayName("REQ-56 任务消息缺少待打标记录：显式失败并回发失败状态，任务可人工重试")
    void req56_missingRecords_explicitFailure() throws Exception {
        String payload = objectMapper.writeValueAsString(
                new TaggingConsumer.TaggingTaskMessage(TASK_CODE, null, List.of()));

        assertThatThrownBy(() -> consumer.consume(payload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少待打标记录");

        JsonNode failureResult = captureResult(TASK_CODE);
        assertThat(failureResult.get("status").asText()).isEqualTo("FAILED");
        assertThat(failureResult.get("records")).isEmpty();
    }

    @Test
    @DisplayName("AC-57 并发处理后回执记录顺序与提交顺序一致")
    void ac57_concurrentWorkers_keepResultOrder() throws Exception {
        stubSkill(10L);
        stubCollab(true, "AI_APP_DEV", 10L);
        stubFamily("软件研发", 10L);
        stubSoftCloud(10L, "南京云创", 1, 10L);

        consumer.consume(payload(TASK_CODE, record(101L, 10L, "南京云创"),
                record(102L, 10L, "南京云创")));

        JsonNode result = captureResult(TASK_CODE);
        assertThat(result.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(result.get("records").get(0).get("recordId").asLong()).isEqualTo(101L);
        assertThat(result.get("records").get(1).get("recordId").asLong()).isEqualTo(102L);
        assertThat(result.get("companies")).hasSize(1);
    }

    private static Stream<Arguments> aiCollabCases() {
        // v3.72 规则预判优先：JD 含 AI 关键词且无测试/运维关键词 → 统一判为 AI_APP_DEV，模型子类不生效。
        return Stream.of(
                Arguments.of(true, "AI_APP_DEV", 1, "AI_APP_DEV"),
                Arguments.of(true, "AI_TEST_OPS", 1, "AI_APP_DEV"),
                Arguments.of(false, "AI_APP_DEV", 1, "AI_APP_DEV"));
    }

    private static Stream<Arguments> jobFamilyCases() {
        return Stream.of(
                Arguments.of("软件研发", "SOFTWARE_RD"),
                Arguments.of("数据与 AI", "DATA_AI"),
                Arguments.of("测试运维", "TEST_OPS"),
                Arguments.of("产品设计", "PRODUCT_DESIGN"),
                Arguments.of("产品运营", null));
    }

    private TaggingConsumer.TaggingRecord record(long recordId, Long companyId, String companyName) {
        return new TaggingConsumer.TaggingRecord(recordId, companyId, companyName, JOB_NAME, JD);
    }

    private String payload(String taskCode, TaggingConsumer.TaggingRecord... records)
            throws Exception {
        return objectMapper.writeValueAsString(
                new TaggingConsumer.TaggingTaskMessage(taskCode, null, List.of(records)));
    }

    private JsonNode captureResult(String businessKey) throws Exception {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher, times(1))
                .publish(eq(MqTopic.AI_TAGGING_RESULT), eq(businessKey), captor.capture());
        return objectMapper.readTree(captor.getValue());
    }

    private void stubSkill(long tokens) {
        when(modelClient.extractSkillTagsBatch(eq(MODEL_ID), anyList())).thenAnswer(invocation -> {
            List<TaggingModelClient.JobInput> jobs = invocation.getArgument(1);
            List<TaggingModelClient.BatchSkillExtraction> results = jobs.stream()
                    .map(job -> new TaggingModelClient.BatchSkillExtraction(
                            job.recordId(),
                            List.of(new TaggingModelClient.SkillTag("Java", "负责后端开发", 0)),
                            List.of(new TaggingModelClient.SkillTag("Git", "使用 Git 协作", 0)),
                            List.of(new TaggingModelClient.SkillTag("代码评审", "参与代码评审", 0)),
                            "92%"))
                    .toList();
            return new TaggingModelClient.CallResult<>(results, tokens);
        });
    }

    private void stubCollab(boolean collab, String subtype, long tokens) {
        when(modelClient.tagAiCollab(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.AiCollabTagging(collab, subtype), tokens));
    }

    private void stubFamily(String family, long tokens) {
        when(modelClient.classifyJobFamily(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(family, tokens));
    }

    private void stubSoftCloud(long companyId, String companyName, int aiFlag, long tokens) {
        when(modelClient.tagSoftDigitalCloud(MODEL_ID, companyId, companyName)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.SoftCloudTagging(aiFlag), tokens));
    }
}
