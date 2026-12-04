package com.xjy.data.mq;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * T135：tag-changed 事件契约测试（生产端）：合并/修改标签发布事件，字段与 curriculum-service 消费端一致，
 * 同一合并操作重复发布业务键一致，配合消费端幂等去重。
 * Implements: spec.md#REQ-53、ASM-03；plan.md#4.4 ④；db-design.md#LR-03、TABLE-22。
 */
class TagChangedEventTest {

    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private TagChangedPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new TagChangedPublisher(messagePublisher, objectMapper, clock);
    }

    @Test
    @DisplayName("REQ-53 合并标签事件：进入 tag-changed Topic，契约字段=变更类型/保留标签/被合并标签列表")
    void req53_mergeEvent_contractFields() throws Exception {
        publisher.publishMerge(1L, List.of(3L, 2L));

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.TAG_CHANGED), eq("MERGE-1-2_3"),
                payload.capture());
        JsonNode event = objectMapper.readTree(payload.getValue());
        assertThat(event.size()).isEqualTo(3);
        assertThat(event.has("changeType")).isTrue();
        assertThat(event.has("keepTagId")).isTrue();
        assertThat(event.has("mergedTagIds")).isTrue();
        assertThat(event.get("changeType").asText()).isEqualTo("合并");
        assertThat(event.get("keepTagId").asLong()).isEqualTo(1L);
        assertThat(event.get("mergedTagIds")).extracting(JsonNode::asLong)
                .containsExactly(2L, 3L);
    }

    @Test
    @DisplayName("REQ-53 修改标签事件：进入 tag-changed Topic，被合并标签列表为空")
    void req53_modifyEvent_contractFields() throws Exception {
        publisher.publishModified(5L);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.TAG_CHANGED),
                eq("MODIFY-5-" + clock.millis()), payload.capture());
        JsonNode event = objectMapper.readTree(payload.getValue());
        assertThat(event.get("changeType").asText()).isEqualTo("修改");
        assertThat(event.get("keepTagId").asLong()).isEqualTo(5L);
        assertThat(event.get("mergedTagIds").isArray()).isTrue();
        assertThat(event.get("mergedTagIds")).isEmpty();
    }

    @Test
    @DisplayName("REQ-53 同一合并操作重复发布：业务键与事件体一致，消费端按幂等键去重")
    void req53_repeatedMergePublish_keepsIdempotentKey() {
        publisher.publishMerge(1L, List.of(2L, 3L));
        publisher.publishMerge(1L, List.of(3L, 2L));

        ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> payloads = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher, times(2)).publish(eq(MqTopic.TAG_CHANGED), keys.capture(),
                payloads.capture());
        assertThat(keys.getAllValues()).containsExactly("MERGE-1-2_3", "MERGE-1-2_3");
        assertThat(payloads.getAllValues().get(0)).isEqualTo(payloads.getAllValues().get(1));
    }
}
