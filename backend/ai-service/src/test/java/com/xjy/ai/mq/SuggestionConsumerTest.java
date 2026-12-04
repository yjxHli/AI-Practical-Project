package com.xjy.ai.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.client.SuggestionInputClient;
import com.xjy.ai.model.SuggestionInput;
import com.xjy.ai.service.SuggestionAnalysisService;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T209：建议生成消费者测试（AC-25/UH-18）。
 * 消费 suggestion-task → 分析 → 回发 suggestion-result；ADJ 编号/状态系统生成；幂等；输入不可用显式失败。
 * Implements: spec.md#REQ-20、AC-25；plan.md#4.4 suggestion-task/result。
 */
@DisplayName("SuggestionConsumer 建议生成消费（AC-25）")
class SuggestionConsumerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SuggestionInputClient inputClient = mock(SuggestionInputClient.class);
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private SuggestionConsumer consumer;

    private static final String TASK_JSON = "{\"taskId\":\"SUG-1\",\"academicYear\":\"2025-2026\","
            + "\"versionNo\":\"V1\",\"periodType\":\"QUARTER\",\"periodValue\":\"2026Q3\","
            + "\"scopes\":[\"DIRECTION\",\"COURSE_CONTENT\",\"SKILL_POINT\"],\"remark\":null,"
            + "\"sampleSize\":15}";

    @BeforeEach
    void setUp() {
        consumer = new SuggestionConsumer(objectMapper, inputClient,
                new SuggestionAnalysisService(), idempotentGuard, messagePublisher, clock);
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true);
    }

    @Test
    @DisplayName("AC-25 消费任务：回发 suggestion-result，含 ADJ 编号/类型/优先级/标题/描述/依据与待确认状态")
    void ac25_publishesResultWithSystemFields() throws Exception {
        when(inputClient.fetch("QUARTER", "2026Q3")).thenReturn(new SuggestionInput(15,
                List.of(new SuggestionInput.HotSkill(1L, "Java", 10L),
                        new SuggestionInput.HotSkill(2L, "Spring", 5L)),
                List.of(2L),
                List.of(new SuggestionInput.FamilyDemand("SOFTWARE_RD", 15L))));

        consumer.consume(TASK_JSON);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.SUGGESTION_RESULT), eq("SUG-1"),
                payload.capture());
        JsonNode result = objectMapper.readTree(payload.getValue());
        assertThat(result.get("taskId").asText()).isEqualTo("SUG-1");
        assertThat(result.get("status").asText()).isEqualTo("COMPLETED");
        JsonNode items = result.get("suggestions");
        assertThat(items.size()).isEqualTo(3);
        assertThat(items.get(0).get("adjNo").asText()).isEqualTo("ADJ-20261130-001");
        assertThat(items.get(0).get("recommendedType").asText()).isEqualTo("专业方向");
        assertThat(items.get(1).get("recommendedType").asText()).isEqualTo("知识技能点");
        assertThat(items.get(1).get("level").asText()).isEqualTo("高优先级");
        assertThat(items.get(1).get("accordingTo").size()).isEqualTo(2);
        assertThat(items.get(2).get("recommendedType").asText()).isEqualTo("课程内容");
        for (JsonNode item : items) {
            assertThat(item.get("title").asText()).isNotBlank();
            assertThat(item.get("desc").asText()).isNotBlank();
            assertThat(item.get("status").asText()).isEqualTo("待确认");
            assertThat(item.get("dataTags").isArray()).isTrue();
            assertThat(item.get("confidence").isNull()).isTrue();
        }
    }

    @Test
    @DisplayName("UH-18 重复投递：幂等键命中后不重复分析与回发")
    void uh18_duplicateDeliveryIsIdempotent() {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(false);

        consumer.consume(TASK_JSON);

        verify(inputClient, never()).fetch(anyString(), anyString());
        verify(messagePublisher, never()).publish(eq(MqTopic.SUGGESTION_RESULT), anyString(),
                anyString());
    }

    @Test
    @DisplayName("AC-25 分析输入不可用：显式失败并转死信")
    void ac25_inputUnavailableGoesToDeadLetter() {
        when(inputClient.fetch("QUARTER", "2026Q3")).thenReturn(null);

        assertThatThrownBy(() -> consumer.consume(TASK_JSON))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("建议分析输入不可用");
        verify(messagePublisher).publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
        verify(messagePublisher, never()).publish(eq(MqTopic.SUGGESTION_RESULT), anyString(),
                anyString());
    }

    @Test
    @DisplayName("AC-25 消息非法：显式失败")
    void ac25_invalidPayloadRejected() {
        assertThatThrownBy(() -> consumer.consume("{\"academicYear\":\"x\"}"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("缺少任务编码");
    }
}
