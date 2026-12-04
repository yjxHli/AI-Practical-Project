package com.xjy.mq;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * MQ 消费幂等与重试/死信测试（T013）。
 * Implements: plan.md#1.4 AD-04、plan.md#5.2 ⑥、plan.md#4.1 UH-18；spec.md#AC-57。
 */
class IdempotentConsumerTest {

    private final Set<String> processedKeys = new HashSet<>();
    private final IdempotentGuard guard = processedKeys::add;
    private final List<PublishedMessage> deadLetters = new ArrayList<>();
    private final MessagePublisher deadLetterPublisher =
            (topic, businessKey, payload) -> deadLetters.add(new PublishedMessage(topic, businessKey, payload));

    @Test
    void duplicateDelivery_onlyProcessedOnce() {
        ReliableConsumer consumer = new ReliableConsumer(guard, deadLetterPublisher, 3);
        AtomicInteger invocations = new AtomicInteger();
        Consumer<String> handler = payload -> invocations.incrementAndGet();

        consumer.consume(MqTopic.AI_TAGGING_TASK, "task-1", "{}", handler);
        consumer.consume(MqTopic.AI_TAGGING_TASK, "task-1", "{}", handler);

        assertThat(invocations).hasValue(1);
        assertThat(deadLetters).isEmpty();
    }

    @Test
    void transientFailure_retriesThenSucceeds_withoutDeadLetter() {
        ReliableConsumer consumer = new ReliableConsumer(guard, deadLetterPublisher, 3);
        AtomicInteger attempts = new AtomicInteger();

        consumer.consume(MqTopic.AI_TAGGING_TASK, "task-2", "{}", payload -> {
            if (attempts.incrementAndGet() < 3) {
                throw new IllegalStateException("模型调用超时");
            }
        });

        assertThat(attempts).hasValue(3);
        assertThat(deadLetters).isEmpty();
    }

    @Test
    void persistentFailure_afterRetryLimit_goesToDeadLetter_andFailsExplicitly() {
        ReliableConsumer consumer = new ReliableConsumer(guard, deadLetterPublisher, 2);
        AtomicInteger attempts = new AtomicInteger();

        assertThatThrownBy(() -> consumer.consume(MqTopic.SUGGESTION_TASK, "task-3", "{\"x\":1}",
                payload -> {
                    attempts.incrementAndGet();
                    throw new IllegalStateException("持续失败");
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("持续失败");

        assertThat(attempts).hasValue(2);
        assertThat(deadLetters).hasSize(1);
        PublishedMessage deadLetter = deadLetters.get(0);
        assertThat(deadLetter.topic()).isEqualTo(MqTopic.DEAD_LETTER);
        assertThat(deadLetter.businessKey()).contains("suggestion-task").contains("task-3");
        assertThat(deadLetter.payload()).isEqualTo("{\"x\":1}");
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisGuard_marksBusinessKeyOnlyOnce() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenReturn(true, false);
        RedisIdempotentGuard redisGuard = new RedisIdempotentGuard(redisTemplate);

        assertThat(redisGuard.tryMarkProcessed("ai-tagging-task:1")).isTrue();
        assertThat(redisGuard.tryMarkProcessed("ai-tagging-task:1")).isFalse();
    }

    private record PublishedMessage(MqTopic topic, String businessKey, String payload) {
    }
}
