package com.xjy.mq;

import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;

/**
 * Redis 幂等守卫：业务键 setnx 去重（保留 7 天，覆盖 MQ 重投窗口）。
 * Implements: plan.md#1.4 AD-04/AD-06、plan.md#4.1 UH-18。
 */
public class RedisIdempotentGuard implements IdempotentGuard {

    private static final String KEY_PREFIX = "mq:idempotent:";
    private static final Duration TTL = Duration.ofDays(7);

    private final StringRedisTemplate redisTemplate;

    public RedisIdempotentGuard(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public boolean tryMarkProcessed(String dedupKey) {
        Boolean firstTime = redisTemplate.opsForValue()
                .setIfAbsent(KEY_PREFIX + dedupKey, "1", TTL);
        return Boolean.TRUE.equals(firstTime);
    }

    @Override
    public void release(String dedupKey) {
        redisTemplate.delete(KEY_PREFIX + dedupKey);
    }
}
