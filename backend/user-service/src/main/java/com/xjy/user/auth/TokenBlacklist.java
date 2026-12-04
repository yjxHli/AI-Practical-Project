package com.xjy.user.auth;

import com.xjy.auth.JwtCodec;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/**
 * JWT 黑名单写入：按 tokenId（jti）写 Redis，供网关即时拒绝已吊销 token。
 * 用户级吊销用于停用/强制下线/密码重置：网关拒绝签发时间不晚于吊销时刻的 token。
 * Implements: plan.md#1.4 AD-11/AD-06；spec.md#REQ-02、AC-65。
 */
@Component
public class TokenBlacklist {

    private final StringRedisTemplate redisTemplate;

    public TokenBlacklist(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    public void revoke(String tokenId, Duration ttl) {
        redisTemplate.opsForValue().set(JwtCodec.blacklistKey(tokenId), "1", ttl);
    }

    public void revokeUser(long userId, Duration ttl) {
        redisTemplate.opsForValue().set(JwtCodec.userRevokedKey(userId),
                String.valueOf(Instant.now().toEpochMilli()), ttl);
    }
}
