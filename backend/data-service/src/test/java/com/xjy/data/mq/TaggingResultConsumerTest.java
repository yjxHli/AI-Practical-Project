package com.xjy.data.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.data.model.JobTagEntity;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 打标回执消费测试（T123）。
 * Implements: spec.md#REQ-56、AC-57、AC-85、INV-03/04/09；plan.md#5.2 ③。
 */
class TaggingResultConsumerTest {

    private static final String TASK_CODE = "IMP-20261128-001";
    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-28T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final LocalDateTime NOW = LocalDateTime.now(CLOCK);

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final TaggingResultMapper taggingResultMapper = mock(TaggingResultMapper.class);
    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);

    private TaggingResultConsumer consumer;

    @BeforeEach
    void setUp() {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true);
        AtomicLong tagIds = new AtomicLong(1000L);
        doAnswer(invocation -> {
            JobTagEntity tag = invocation.getArgument(0);
            tag.setId(tagIds.incrementAndGet());
            return 1;
        }).when(taggingResultMapper).insertJobTag(any(JobTagEntity.class));
        consumer = new TaggingResultConsumer(objectMapper, taggingResultMapper, importTaskMapper,
                new com.xjy.data.service.StandardTagMatcher(), messagePublisher, idempotentGuard,
                mock(com.xjy.data.stats.DashboardCache.class), CLOCK);
    }

    @Test
    @DisplayName("AC-57 打标回执落位：标注完成、岗位族、AI 协同子类、标签映射、企业标记与分析指标")
    void ac57_completedResult_appliesTagsAndMetrics() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));
        when(taggingResultMapper.findJob(102L))
                .thenReturn(new TaggingResultMapper.JobRow(102L, 1L, "DATA_AI", "COMPLETED", false));
        when(taggingResultMapper.findStdTagId("Java", "技能")).thenReturn(5L);
        when(taggingResultMapper.findStdTagId("Git", "技能")).thenReturn(null);
        when(taggingResultMapper.findStdTagId("Git", "工具")).thenReturn(null);
        when(taggingResultMapper.findStdTagId("代码评审", "工程能力")).thenReturn(null);

        TaggingResultConsumer.TaggingMetrics metrics = consumer.apply(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(
                        record(101L, List.of("Java", "Git"), List.of("Git"),
                                List.of("代码评审"), 1, "AI_APP_DEV", "SOFTWARE_RD", "90%"),
                        record(102L, List.of("Java"), List.of(), List.of(),
                                0, "AI_APP_DEV", null, "80%")),
                List.of(new TaggingResultConsumer.CompanyResult(10L, "南京云创", 1)), null));

        assertThat(metrics.recognizedSkillTagCount()).isEqualTo(4);
        assertThat(metrics.newSkillTagCount()).isEqualTo(3);
        assertThat(metrics.recognizedJobFamilyCount()).isEqualTo(1);
        assertThat(metrics.newJobFamilyCount()).isEqualTo(1);
        assertThat(metrics.averageConfidencePct()).isEqualByComparingTo(new BigDecimal("85.0"));

        verify(taggingResultMapper).markCompleted(101L, "SOFTWARE_RD", 1, "AI_APP_DEV");
        verify(taggingResultMapper).markCompleted(102L, null, 0, null);
        verify(taggingResultMapper, times(5)).insertJobTag(any(JobTagEntity.class));
        verify(taggingResultMapper, times(2)).insertTagMapping(anyLong(), eq(5L), eq("MAPPED"),
                eq("AI"));
        verify(taggingResultMapper, times(3)).insertTagMapping(anyLong(), isNull(), eq("UNMAPPED"),
                eq("AI"));
        verify(taggingResultMapper).updateSoftDigitalCloudFlag(10L, 1);
        verify(importTaskMapper).markTaggingCompleted(TASK_CODE, NOW);
    }

    @Test
    @DisplayName("REQ-11 四类岗位族：PRODUCT_DESIGN 打标回执可正常落位")
    void productDesignFamilyAccepted() {
        when(taggingResultMapper.findJob(103L))
                .thenReturn(new TaggingResultMapper.JobRow(103L, 1L, null, "PENDING", false));

        TaggingResultConsumer.TaggingMetrics metrics = consumer.apply(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(103L, List.of(), List.of(), List.of(),
                        0, null, "PRODUCT_DESIGN", "80%")),
                null, null));

        assertThat(metrics.recognizedJobFamilyCount()).isEqualTo(1);
        verify(taggingResultMapper).markCompleted(103L, "PRODUCT_DESIGN", 0, null);
    }

    @Test
    @DisplayName("REQ-08 抽取标签精确未命中时按近似匹配映射标准标签（APPROX）")
    void req08_approximateTagMapping() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));
        when(taggingResultMapper.findStdTagId("Kubernets", "技能")).thenReturn(null);
        when(taggingResultMapper.listActiveStdTags()).thenReturn(List.of(
                new TaggingResultMapper.StdTagRow(2L, "Kubernetes", "技能")));

        consumer.apply(message(TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(101L, List.of("Kubernets"), List.of(), List.of(),
                        0, null, "SOFTWARE_RD", "90%")),
                List.of(), null));

        verify(taggingResultMapper).insertTagMapping(anyLong(), eq(2L), eq("MAPPED"),
                eq("APPROX"));
    }

    @Test
    @DisplayName("REQ-09 抽取标签落库保留 JD 原文依据与 AI 相关信号")
    void req09_extractedTag_persistsEvidenceAndAiSignal() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));

        consumer.apply(message(TaggingResultConsumer.STATUS_COMPLETED,
                List.of(new TaggingResultConsumer.RecordResult(101L,
                        new TaggingResultConsumer.SkillTags(
                                List.of(new TaggingResultConsumer.TagItem("大模型应用开发",
                                        "负责大模型应用开发与落地", 1)),
                                List.of(), List.of()),
                        0, null, "SOFTWARE_RD", "90%")),
                List.of(), null));

        ArgumentCaptor<JobTagEntity> captor = ArgumentCaptor.forClass(JobTagEntity.class);
        verify(taggingResultMapper).insertJobTag(captor.capture());
        assertThat(captor.getValue().getEvidenceText()).isEqualTo("负责大模型应用开发与落地");
        assertThat(captor.getValue().getAiSignal()).isEqualTo(1);
    }

    @Test
    @DisplayName("REQ-09 AI 相关信号非法：显式失败，不写入标签")
    void req09_invalidAiSignal_explicitFailure() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));

        assertThatThrownBy(() -> consumer.apply(message(TaggingResultConsumer.STATUS_COMPLETED,
                List.of(new TaggingResultConsumer.RecordResult(101L,
                        new TaggingResultConsumer.SkillTags(
                                List.of(new TaggingResultConsumer.TagItem("Java", "JD 原文", 2)),
                                List.of(), List.of()),
                        0, null, "SOFTWARE_RD", "90%")),
                List.of(), null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AI 相关信号非法");
        verify(taggingResultMapper, never()).insertJobTag(any(JobTagEntity.class));
    }

    @Test
    @DisplayName("AC-85 打标失败回执：岗位标注置失败、任务置失败，不写标签/岗位族/AI 协同/企业标记")
    void ac85_failedResult_marksFailedWithoutTagging() throws Exception {
        TaggingResultConsumer.TaggingResultMessage message = message(
                TaggingResultConsumer.STATUS_FAILED,
                List.of(record(101L, List.of("Java"), List.of(), List.of(),
                        1, "AI_APP_DEV", "SOFTWARE_RD", "90%")),
                List.of(new TaggingResultConsumer.CompanyResult(10L, "南京云创", 1)),
                "模型超时");

        consumer.consume(objectMapper.writeValueAsString(message));

        verify(taggingResultMapper).markFailed(101L);
        verify(importTaskMapper).markTaggingFailed(TASK_CODE, "模型超时", NOW);
        verify(taggingResultMapper, never()).markCompleted(anyLong(), any(), anyInt(), any());
        verify(taggingResultMapper, never()).insertJobTag(any(JobTagEntity.class));
        verify(taggingResultMapper, never()).updateSoftDigitalCloudFlag(anyLong(), anyInt());
    }

    @Test
    @DisplayName("REQ-56 失败回执无岗位记录：仍将任务置为失败，便于人工重试")
    void req56_failedResultWithoutRecords_marksTaskFailed() throws Exception {
        TaggingResultConsumer.TaggingResultMessage message = message(
                TaggingResultConsumer.STATUS_FAILED, List.of(), List.of(), "模型未生效");

        consumer.consume(objectMapper.writeValueAsString(message));

        verify(importTaskMapper).markTaggingFailed(TASK_CODE, "模型未生效", NOW);
        verify(taggingResultMapper, never()).markFailed(anyLong());
    }

    @Test
    @DisplayName("UH-18 同一批次回执重复投递：仅生效 1 次")
    void uh18_duplicateResult_onlyAppliedOnce() throws Exception {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true, false);
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));
        String payload = objectMapper.writeValueAsString(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(101L, List.of("Java"), List.of(), List.of(),
                        0, null, "SOFTWARE_RD", "90%")),
                List.of(), null));

        consumer.consume(payload);
        consumer.consume(payload);

        verify(taggingResultMapper, times(1)).markCompleted(101L, "SOFTWARE_RD", 0, null);
        ArgumentCaptor<String> dedupKey = ArgumentCaptor.forClass(String.class);
        verify(idempotentGuard, times(2)).tryMarkProcessed(dedupKey.capture());
        assertThat(dedupKey.getAllValues()).containsExactly(
                "ai-tagging-result:" + TASK_CODE, "ai-tagging-result:" + TASK_CODE);
    }

    @Test
    @DisplayName("REQ-56 成功回执缺少岗位记录：显式失败，不更新标注状态")
    void req56_missingRecords_explicitFailure() throws Exception {
        String payload = objectMapper.writeValueAsString(message(
                TaggingResultConsumer.STATUS_COMPLETED, List.of(), List.of(), null));

        assertThatThrownBy(() -> consumer.consume(payload))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少岗位记录");

        verify(taggingResultMapper, never()).markCompleted(anyLong(), any(), anyInt(), any());
        verify(messagePublisher, times(1))
                .publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-57 AI 协同子类非法：显式失败，CK-15 非协同子类回写为 NULL")
    void ac57_aiCollabSubtype_validationAndNullForNonCollab() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));

        assertThatThrownBy(() -> consumer.apply(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(101L, List.of(), List.of(), List.of(),
                        1, "AI_DEVOPS", "SOFTWARE_RD", "90%")),
                List.of(), null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("AI 协同子类非法");
        verify(taggingResultMapper, never()).markCompleted(anyLong(), any(), anyInt(), any());

        TaggingResultConsumer.TaggingMetrics metrics = consumer.apply(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(101L, List.of(), List.of(), List.of(),
                        0, "AI_APP_DEV", "SOFTWARE_RD", "90%")),
                List.of(), null));
        assertThat(metrics.recognizedSkillTagCount()).isZero();
        verify(taggingResultMapper).markCompleted(101L, "SOFTWARE_RD", 0, null);
    }

    @Test
    @DisplayName("INV-03 已存在抽取标签不重复写入，原始标签只增保留")
    void inv03_existingTag_notDuplicated() {
        when(taggingResultMapper.findJob(101L))
                .thenReturn(new TaggingResultMapper.JobRow(101L, 1L, null, "PENDING", false));
        when(taggingResultMapper.countExtractedTag(101L, "Java", "技能")).thenReturn(1);

        TaggingResultConsumer.TaggingMetrics metrics = consumer.apply(message(
                TaggingResultConsumer.STATUS_COMPLETED,
                List.of(record(101L, List.of("Java"), List.of(), List.of(),
                        0, null, "SOFTWARE_RD", "90%")),
                List.of(), null));

        assertThat(metrics.recognizedSkillTagCount()).isEqualTo(1);
        assertThat(metrics.newSkillTagCount()).isZero();
        verify(taggingResultMapper, never()).insertJobTag(any(JobTagEntity.class));
        verify(taggingResultMapper, never()).insertTagMapping(anyLong(), any(), anyString(),
                anyString());
    }

    private TaggingResultConsumer.TaggingResultMessage message(
            String status, List<TaggingResultConsumer.RecordResult> records,
            List<TaggingResultConsumer.CompanyResult> companies, String errorMessage) {
        return new TaggingResultConsumer.TaggingResultMessage(TASK_CODE, status, records,
                companies, errorMessage, null);
    }

    private TaggingResultConsumer.RecordResult record(long recordId, List<String> skills,
                                                      List<String> tools,
                                                      List<String> engineeringAbilities,
                                                      int aiCollabFlag, String aiCollabType,
                                                      String jobFamily, String confidence) {
        return new TaggingResultConsumer.RecordResult(recordId,
                new TaggingResultConsumer.SkillTags(tagItems(skills), tagItems(tools),
                        tagItems(engineeringAbilities)),
                aiCollabFlag, aiCollabType, jobFamily, confidence);
    }

    private List<TaggingResultConsumer.TagItem> tagItems(List<String> names) {
        return names.stream()
                .map(name -> new TaggingResultConsumer.TagItem(name, "JD 原文依据", 0))
                .toList();
    }
}
