package com.xjy.mq;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;

import java.nio.charset.StandardCharsets;

/**
 * RocketMQ 发送封装：业务键写入 Message Keys，发送失败显式抛出。
 * Implements: plan.md#1.4 AD-04；spec.md#INV-07。
 */
public class RocketMqMessagePublisher implements MessagePublisher {

    private final DefaultMQProducer producer;

    public RocketMqMessagePublisher(DefaultMQProducer producer) {
        this.producer = producer;
    }

    @Override
    public void publish(MqTopic topic, String businessKey, String payload) {
        Message message = new Message(topic.topicName(), payload.getBytes(StandardCharsets.UTF_8));
        message.setKeys(businessKey);
        try {
            producer.send(message);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new MessagePublishException(
                    "MQ 发送被中断 topic=" + topic.topicName() + ", key=" + businessKey, ex);
        } catch (Exception ex) {
            throw new MessagePublishException(
                    "MQ 发送失败 topic=" + topic.topicName() + ", key=" + businessKey, ex);
        }
    }
}
