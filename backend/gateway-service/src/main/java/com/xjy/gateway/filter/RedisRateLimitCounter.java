package com.xjy.gateway.filter;

import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * Redis 固定窗口计数实现：首次计数时设置窗口过期。
 * Implements: plan.md#1.4 AD-06；plan.md#4.4 Redis 用途（网关限流计数）。
 */
@Component
public class RedisRateLimitCounter implements RateLimitCounter {

    private final ReactiveStringRedisTemplate redisTemplate;

    public RedisRateLimitCounter(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<Long> increment(String key, Duration window) {
        return redisTemplate.opsForValue()
                .increment(key)
                .flatMap(count -> count != null && count == 1L
                        ? redisTemplate.expire(key, window).thenReturn(count)
                        : Mono.just(count == null ? 0L : count));
    }
}
