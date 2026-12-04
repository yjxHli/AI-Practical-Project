package com.xjy.data.config;

import com.xjy.data.mq.SuggestionResultConsumer;
import com.xjy.mq.MqTopic;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.client.exception.MQClientException;
import org.apache.rocketmq.common.message.MessageExt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;

/**
 * 建议结果消费者装配：仅当配置 rocketmq.name-server 时启用，订阅 suggestion-result。
 * 回执驱动建议落库与生成任务进度（待处理 → 已完成/失败）。
 * Implements: plan.md#4.4 suggestion-result、#1.4 AD-04；spec.md#REQ-20。
 */
@Configuration
@ConditionalOnProperty(name = "rocketmq.name-server")
public class SuggestionResultConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(SuggestionResultConsumerConfig.class);

    @Bean(destroyMethod = "shutdown")
    public DefaultMQPushConsumer suggestionResultMqConsumer(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${rocketmq.consumer.suggestion-result-group:data-suggestion-result-consumer}")
            String consumerGroup,
            SuggestionResultConsumer suggestionResultConsumer) throws MQClientException {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(nameServer);
        consumer.subscribe(MqTopic.SUGGESTION_RESULT.topicName(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                try {
                    suggestionResultConsumer.consume(
                            new String(message.getBody(), StandardCharsets.UTF_8));
                } catch (RuntimeException ex) {
                    log.error("建议结果消费失败，稍后重试 msgId={}, keys={}", message.getMsgId(),
                            message.getKeys(), ex);
                    return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                }
            }
            return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
        });
        consumer.start();
        return consumer;
    }
}
