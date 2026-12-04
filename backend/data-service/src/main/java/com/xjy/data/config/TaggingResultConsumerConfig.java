package com.xjy.data.config;

import com.xjy.data.mq.TaggingResultConsumer;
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
 * 打标回执消费者装配：仅当配置 rocketmq.name-server 时启用，订阅 ai-tagging-result。
 * 回执驱动导入任务 分析中 → 已完成/失败 与标注结果回写。
 * Implements: plan.md#4.4 ai-tagging-result、#1.4 AD-04；spec.md#REQ-56。
 */
@Configuration
@ConditionalOnProperty(name = "rocketmq.name-server")
public class TaggingResultConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(TaggingResultConsumerConfig.class);

    @Bean(destroyMethod = "shutdown")
    public DefaultMQPushConsumer taggingResultMqConsumer(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${rocketmq.consumer.tagging-result-group:data-tagging-result-consumer}")
            String consumerGroup,
            TaggingResultConsumer taggingResultConsumer) throws MQClientException {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(nameServer);
        consumer.subscribe(MqTopic.AI_TAGGING_RESULT.topicName(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                try {
                    taggingResultConsumer.consume(
                            new String(message.getBody(), StandardCharsets.UTF_8));
                } catch (RuntimeException ex) {
                    log.error("打标回执消费失败，稍后重试 msgId={}, keys={}", message.getMsgId(),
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
