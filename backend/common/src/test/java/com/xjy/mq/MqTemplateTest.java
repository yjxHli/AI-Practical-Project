package com.xjy.mq;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * MQ 收发封装测试（T013）：Topic 白名单（§4.4 清单外零新增）与发送语义。
 * Implements: plan.md#4.4 中间件使用清单；plan.md#1.4 AD-04；spec.md#AC-57。
 */
class MqTemplateTest {

    @Test
    void topics_matchPlanWhitelistExactly() {
        Set<String> topicNames = Arrays.stream(MqTopic.values())
                .map(MqTopic::topicName)
                .collect(Collectors.toSet());

        assertThat(topicNames).containsExactlyInAnyOrder(
                "ai-tagging-task", "ai-tagging-result",
                "suggestion-task", "suggestion-result",
                "audit-log", "tag-changed", "dead-letter");
    }

    @Test
    void publisher_sendsMessageWithTopicBusinessKeyAndPayload() throws Exception {
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        RocketMqMessagePublisher publisher = new RocketMqMessagePublisher(producer);

        publisher.publish(MqTopic.AUDIT_LOG, "trace-1", "{\"operation\":\"创建账号\"}");

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(captor.capture());
        Message message = captor.getValue();
        assertThat(message.getTopic()).isEqualTo("audit-log");
        assertThat(message.getKeys()).isEqualTo("trace-1");
        assertThat(new String(message.getBody(), StandardCharsets.UTF_8))
                .isEqualTo("{\"operation\":\"创建账号\"}");
    }

    @Test
    void publisher_wrapsSendFailureExplicitly() throws Exception {
        DefaultMQProducer producer = mock(DefaultMQProducer.class);
        when(producer.send(any(Message.class))).thenThrow(new IllegalStateException("broker down"));
        RocketMqMessagePublisher publisher = new RocketMqMessagePublisher(producer);

        assertThatThrownBy(() -> publisher.publish(MqTopic.AUDIT_LOG, "trace-1", "{}"))
                .isInstanceOf(MessagePublishException.class)
                .hasMessageContaining("audit-log")
                .hasMessageContaining("trace-1");
    }
}
