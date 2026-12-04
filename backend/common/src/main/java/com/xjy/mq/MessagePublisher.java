package com.xjy.mq;

/**
 * MQ 消息发送统一出口（Topic 受 {@link MqTopic} 白名单约束）。
 * Implements: plan.md#1.4 AD-04。
 */
@FunctionalInterface
public interface MessagePublisher {

    /**
     * 发送消息。
     *
     * @param topic       目标 Topic（白名单枚举）
     * @param businessKey 业务键（用于消费幂等）
     * @param payload     消息体（JSON 字符串）
     */
    void publish(MqTopic topic, String businessKey, String payload);
}
