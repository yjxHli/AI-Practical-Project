package com.xjy.data.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.service.SuggestionResultService;
import com.xjy.data.service.SuggestionResultService.SuggestionResultItem;
import com.xjy.data.service.SuggestionTaskStore;
import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T241：建议结果消费测试（完成落库并置任务完成、失败显式、幂等、落库失败显式）。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25、INV-07；plan.md#4.4 suggestion-result。
 */
class SuggestionResultConsumerTest {

    private static final String TASK_ID = "SUG-1";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SuggestionResultService suggestionResultService =
            mock(SuggestionResultService.class);
    private final SuggestionTaskStore taskStore = mock(SuggestionTaskStore.class);
    private final IdempotentGuard idempotentGuard = mock(IdempotentGuard.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);

    private SuggestionResultConsumer consumer;

    @BeforeEach
    void setUp() {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true);
        consumer = new SuggestionResultConsumer(objectMapper, suggestionResultService, taskStore,
                idempotentGuard, messagePublisher);
    }

    @Test
    @DisplayName("AC-24/AC-25 完成回执：建议落库并置任务 COMPLETED，进度含条数")
    void ac24_completed_persistsAndMarksCompleted() throws Exception {
        when(suggestionResultService.persist(any())).thenReturn(2);

        consumer.consume(payload("COMPLETED",
                List.of(item("ADJ-20261201-001"), item("ADJ-20261201-002")), null));

        verify(suggestionResultService).persist(any());
        verify(taskStore).update(eq(TASK_ID), eq(SuggestionTaskStore.STATUS_COMPLETED), eq(100),
                contains("2"));
    }

    @Test
    @DisplayName("AC-25 失败回执：任务置 FAILED 并保留诊断文案，不落库建议")
    void ac25_failed_marksFailed() throws Exception {
        consumer.consume(payload("FAILED", List.of(), "模型超时"));

        verify(taskStore).update(TASK_ID, SuggestionTaskStore.STATUS_FAILED, 0, "模型超时");
        verify(suggestionResultService, never()).persist(any());
    }

    @Test
    @DisplayName("UH-18 同一任务结果重复投递：仅落库一次")
    void uh18_duplicate_onlyAppliedOnce() throws Exception {
        when(idempotentGuard.tryMarkProcessed(anyString())).thenReturn(true, false);
        when(suggestionResultService.persist(any())).thenReturn(1);
        String payload = payload("COMPLETED", List.of(item("ADJ-1")), null);

        consumer.consume(payload);
        consumer.consume(payload);

        verify(suggestionResultService, times(1)).persist(any());
    }

    @Test
    @DisplayName("INV-07 落库失败：任务置 FAILED 且异常显式抛出，不静默成功")
    void inv07_persistFailure_explicit() throws Exception {
        when(suggestionResultService.persist(any()))
                .thenThrow(new IllegalStateException("建议编号已存在：ADJ-1"));

        assertThatThrownBy(() -> consumer.consume(
                payload("COMPLETED", List.of(item("ADJ-1")), null)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("建议编号已存在");

        verify(taskStore, times(3)).update(eq(TASK_ID), eq(SuggestionTaskStore.STATUS_FAILED),
                eq(0), contains("建议编号已存在"));
        verify(messagePublisher).publish(eq(MqTopic.DEAD_LETTER), anyString(), anyString());
        verify(taskStore, never()).update(eq(TASK_ID), eq(SuggestionTaskStore.STATUS_COMPLETED),
                anyInt(), anyString());
    }

    private String payload(String status, List<SuggestionResultItem> items, String errorMessage)
            throws Exception {
        return objectMapper.writeValueAsString(
                new SuggestionResultConsumer.SuggestionResultMessage(TASK_ID, status, items,
                        errorMessage));
    }

    private static SuggestionResultItem item(String adjNo) {
        return new SuggestionResultItem(adjNo, "知识技能点", "高优先级", "标题", "描述",
                List.of("依据"), List.of(), null, "待确认");
    }
}
