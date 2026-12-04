package com.xjy.gateway.support;

import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 捕获型消息发送器：记录发出的消息供断言（测试专用）。
 */
public class CapturingMessagePublisher implements MessagePublisher {

    private final List<PublishedMessage> messages = new CopyOnWriteArrayList<>();

    @Override
    public void publish(MqTopic topic, String businessKey, String payload) {
        messages.add(new PublishedMessage(topic, businessKey, payload));
    }

    public List<PublishedMessage> messages() {
        return List.copyOf(messages);
    }

    public void clear() {
        messages.clear();
    }

    public record PublishedMessage(MqTopic topic, String businessKey, String payload) {
    }
}
