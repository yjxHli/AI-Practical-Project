package com.xjy.mq;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.function.Consumer;

/**
 * 可靠消费封装：业务键幂等 → 本地重试 → 超限进死信并显式抛出；终态失败释放幂等标记以便后续重投。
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
        try {
            deadLetterPublisher.publish(MqTopic.DEAD_LETTER, dedupKey, payload);
            log.error("MQ 消费达重试上限已转死信 topic={}, key={}, attempts={}",
                    topic.topicName(), businessKey, maxAttempts);
        } finally {
            // 释放幂等标记：否则 MQ 重投/人工重试会被当作重复投递静默丢弃，任务永久停留在中间态。
            idempotentGuard.release(dedupKey);
        }
        throw lastFailure;
    }
}
