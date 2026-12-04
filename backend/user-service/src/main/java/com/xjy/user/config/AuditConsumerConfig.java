package com.xjy.user.config;

import com.xjy.mq.MqTopic;
import com.xjy.user.mq.AuditLogConsumer;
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
 * 审计消息消费者装配：仅当配置 rocketmq.name-server 时启用（生产经 Nacos/环境变量注入），
 * 订阅 audit-log Topic 并把消息交给 {@link AuditLogConsumer}；消费失败显式重试（最终进入死信）。
 * Implements: plan.md#4.3 审计；plan.md#1.4 AD-04。
 */
@Configuration
@ConditionalOnProperty(name = "rocketmq.name-server")
public class AuditConsumerConfig {

    private static final Logger log = LoggerFactory.getLogger(AuditConsumerConfig.class);

    @Bean(destroyMethod = "shutdown")
    public DefaultMQPushConsumer auditLogMqConsumer(
            @Value("${rocketmq.name-server}") String nameServer,
            @Value("${rocketmq.consumer.group:user-audit-consumer}") String consumerGroup,
            AuditLogConsumer auditLogConsumer) throws MQClientException {
        DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(consumerGroup);
        consumer.setNamesrvAddr(nameServer);
        consumer.subscribe(MqTopic.AUDIT_LOG.topicName(), "*");
        consumer.registerMessageListener((MessageListenerConcurrently) (messages, context) -> {
            for (MessageExt message : messages) {
                try {
                    auditLogConsumer.consume(new String(message.getBody(), StandardCharsets.UTF_8));
                } catch (RuntimeException ex) {
                    log.error("审计消息消费失败，稍后重试 msgId={}, keys={}", message.getMsgId(),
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
