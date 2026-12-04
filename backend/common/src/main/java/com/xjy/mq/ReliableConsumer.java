package com.xjy.mq;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/**
 * 可靠消费封装：业务键幂等 → 本地重试 → 超限进死信并显式抛出。
 * Implements: plan.md#1.4 AD-04/AD-08、plan.md#4.1 UH-18；spec.md#AC-57、INV-07。
 */
public class ReliableConsumer {

    private static final Logger log = LoggerFactory.getLogger(ReliableConsumer.class);

    private final IdempotentGuard idempotentGuard;
    private final MessagePublisher deadLetterPublisher;
    private final int maxAttempts;

    public ReliableConsumer(IdempotentGuard idempotentGuard, MessagePublisher deadLetterPublisher,
                            int maxAttempts) {
        if (maxAttempts < 1) {
            throw new IllegalArgumentException("消费重试上限必须 ≥1，当前=" + maxAttempts);
        }
        this.idempotentGuard = idempotentGuard;
        this.deadLetterPublisher = deadLetterPublisher;
        this.maxAttempts = maxAttempts;
    }

    public void consume(MqTopic topic, String businessKey, String payload, Consumer<String> handler) {
        String dedupKey = topic.topicName() + ":" + businessKey;
        if (!idempotentGuard.tryMarkProcessed(dedupKey)) {
            log.info("重复投递已幂等丢弃 topic={}, key={}", topic.topicName(), businessKey);
            return;
        }
        RuntimeException lastFailure = null;
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                handler.accept(payload);
                return;
            } catch (RuntimeException ex) {
                lastFailure = ex;
                log.warn("MQ 消费失败 topic={}, key={}, attempt={}/{}",
                        topic.topicName(), businessKey, attempt, maxAttempts, ex);
            }
        }
        deadLetterPublisher.publish(MqTopic.DEAD_LETTER, dedupKey, payload);
        log.error("MQ 消费达重试上限已转死信 topic={}, key={}, attempts={}",
                topic.topicName(), businessKey, maxAttempts);
        throw lastFailure;
    }
}
