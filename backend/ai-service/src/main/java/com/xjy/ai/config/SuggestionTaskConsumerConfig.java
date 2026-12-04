package com.xjy.ai.config;

import com.xjy.ai.mq.SuggestionConsumer;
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
 * 建议生成任务消费者装配：仅当配置 rocketmq.name-server 时启用，订阅 suggestion-task。
 * 消费失败显式重试（最终进入死信），不吞错。
 * Implements: plan.md#4.4 suggestion-task、#1.4 AD-04；spec.md#REQ-20。
 */
@Configuration
@ConditionalOnProperty(name = "rocketmq.name-server")
public class SuggestionTaskConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(SuggestionTaskConsumerConfig.class);

    @Bean(destroyMethod = "shutdown")
    public DefaultMQPushConsumer suggestionTaskMqConsumer(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${rocketmq.consumer.suggestion-group:ai-suggestion-consumer}")
            String consumerGroup,
            SuggestionConsumer suggestionConsumer) throws MQClientException {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(nameServer);
        consumer.subscribe(MqTopic.SUGGESTION_TASK.topicName(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                try {
                    suggestionConsumer.consume(
                            new String(message.getBody(), StandardCharsets.UTF_8));
                } catch (RuntimeException ex) {
                    log.error("建议生成任务消费失败，稍后重试 msgId={}, keys={}", message.getMsgId(),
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
