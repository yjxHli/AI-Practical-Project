package com.xjy.curriculum.config;

import com.xjy.mq.IdempotentGuard;
import com.xjy.mq.RedisIdempotentGuard;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * MQ 消费端基础设施装配：消费幂等守卫（业务键 Redis setnx）。
 * Implements: plan.md#1.4 AD-04；plan.md#4.1 UH-18；spec.md#AC-57。
 */
@Configuration
public class MqConsumerConfig {

    @Bean
    public IdempotentGuard idempotentGuard(StringRedisTemplate redisTemplate) {
        return new RedisIdempotentGuard(redisTemplate);
    }
}
