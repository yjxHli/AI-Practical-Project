package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.TaggingResultMapper;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * T096：打标任务投递测试（Topic/批次业务键/消息体、失败显式暴露可重试）。
 * Implements: spec.md#REQ-56、AC-57、INV-09；plan.md#4.4 ai-tagging-task。
 */
class TaggingDispatchServiceTest {

    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final TaggingResultMapper taggingResultMapper = mock(TaggingResultMapper.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private TaggingDispatchService service;

    @BeforeEach
    void setUp() {
        service = new TaggingDispatchService(taggingResultMapper, messagePublisher, objectMapper);
        org.mockito.Mockito.when(taggingResultMapper.listTaggingRecords(org.mockito.ArgumentMatchers.anyLong()))
                .thenReturn(List.of(new TaggingResultMapper.TaggingRecordRow(
                        11L, 5L, "验收企业", "Java开发", "负责后端开发")));
        org.mockito.Mockito.when(taggingResultMapper.listTaggingRecordsByIds(org.mockito.ArgumentMatchers.anyList()))
                .thenReturn(List.of(new TaggingResultMapper.TaggingRecordRow(
                        11L, 5L, "验收企业", "Java开发", "负责后端开发")));
    }

    @Test
    @DisplayName("AC-57 投递打标任务：Topic=ai-tagging-task，批次业务键=任务编码#主键，消息含记录快照")
    void ac57_dispatchTaggingTask() throws Exception {
        service.dispatch(7L, "IMP-20261127-007", 10, 8);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AI_TAGGING_TASK), eq("IMP-20261127-007#7"),
                payload.capture());
        JsonNode body = objectMapper.readTree(payload.getValue());
        assertThat(body.get("taskCode").asText()).isEqualTo("IMP-20261127-007");
        assertThat(body.get("taskId").asLong()).isEqualTo(7L);
        assertThat(body.get("records")).hasSize(1);
        assertThat(body.get("records").get(0).get("recordId").asLong()).isEqualTo(11L);
        assertThat(body.get("records").get(0).get("companyName").asText()).isEqualTo("验收企业");
        assertThat(body.get("records").get(0).get("jobName").asText()).isEqualTo("Java开发");
    }

    @Test
    @DisplayName("AC-57 投递失败显式暴露不吞异常，重试可再次投递成功")
    void ac57_publishFailureExposedAndRetryable() {
        doThrow(new IllegalStateException("MQ 不可用")).doNothing()
                .when(messagePublisher).publish(eq(MqTopic.AI_TAGGING_TASK), eq("IMP-1#1"), any());

        assertThatThrownBy(() -> service.dispatch(1L, "IMP-1", 2, 1))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("MQ 不可用");

        service.dispatch(1L, "IMP-1", 2, 1);
        verify(messagePublisher, org.mockito.Mockito.times(2))
                .publish(eq(MqTopic.AI_TAGGING_TASK), eq("IMP-1#1"), any());
    }

    @Test
    @DisplayName("AC-57 缺少批次业务键（导入任务编码）：显式拒绝，不发送消息")
    void ac57_missingBusinessKey_rejected() {
        assertThatThrownBy(() -> service.dispatch(1L, "  ", 2, 1))
                .isInstanceOf(IllegalArgumentException.class);

        verify(messagePublisher, never()).publish(any(), any(), any());
    }
}
