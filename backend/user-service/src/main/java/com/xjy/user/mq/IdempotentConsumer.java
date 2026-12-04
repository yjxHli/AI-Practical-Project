package com.xjy.user.mq;

import com.xjy.mq.MqTopic;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * MQ 消费幂等：业务键写入 Redis（setnx），重复投递直接跳过；落库失败时释放幂等键以便重试。
 * Implements: plan.md#2.4 关键抽象（IdempotentConsumer）、plan.md#1.2 UH-18。
 */
@Component
public class IdempotentConsumer {

    private static final Duration TTL = Duration.ofDays(90);
    private static final String KEY_PREFIX = "mq:idempotent:";

    private final StringRedisTemplate redisTemplate;

    public IdempotentConsumer(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /**
     * 首次投递返回 true；重复投递（业务键已存在）返回 false。
     */
    public boolean firstDelivery(MqTopic topic, String businessKey) {
        Boolean first = redisTemplate.opsForValue()
                .setIfAbsent(key(topic, businessKey), "1", TTL);
        return Boolean.TRUE.equals(first);
    }

    public void release(MqTopic topic, String businessKey) {
        redisTemplate.delete(key(topic, businessKey));
    }

    private static String key(MqTopic topic, String businessKey) {
        return KEY_PREFIX + topic.topicName() + ":" + businessKey;
    }
}
