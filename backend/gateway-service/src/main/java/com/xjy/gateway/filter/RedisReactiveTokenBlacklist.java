package com.xjy.gateway.filter;

import com.xjy.auth.JwtCodec;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

/**
 * Redis 黑名单查询实现：停用/强制下线写入后下次请求立即生效。
 * Implements: plan.md#1.4 AD-11/AD-06；spec.md#REQ-02、AC-65。
 */
@Component
public class RedisReactiveTokenBlacklist implements ReactiveTokenBlacklist {

    private final ReactiveStringRedisTemplate redisTemplate;

    public RedisReactiveTokenBlacklist(ReactiveStringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public Mono<Boolean> isBlacklisted(String tokenId) {
        return redisTemplate.hasKey(JwtCodec.blacklistKey(tokenId)).defaultIfEmpty(false);
    }

    @Override
    public Mono<Long> userRevocationEpochMillis(long userId) {
        return redisTemplate.opsForValue().get(JwtCodec.userRevokedKey(userId)).map(Long::valueOf);
    }
}
