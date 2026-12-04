package com.xjy.user.auth;

import com.xjy.auth.AuthPrincipal;
import com.xjy.auth.JwtCodec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * JWT 签发/解析与吊销编排（user-service 签发侧）。
 * Implements: plan.md#1.4 AD-11；spec.md#REQ-01、REQ-02、AC-01、AC-65。
 */
@Service
public class JwtService {

    private final JwtCodec codec;
    private final TokenBlacklist tokenBlacklist;
    private final Duration rememberMeTtl;

    public JwtService(@Value("${auth.jwt.secret}") String secret,
                      @Value("${auth.jwt.ttl:2h}") Duration ttl,
                      @Value("${auth.jwt.remember-me-ttl:7d}") Duration rememberMeTtl,
                      TokenBlacklist tokenBlacklist) {
        this.codec = new JwtCodec(secret, ttl, rememberMeTtl);
        this.rememberMeTtl = rememberMeTtl;
        this.tokenBlacklist = tokenBlacklist;
    }

    public String issue(AuthPrincipal principal, boolean rememberMe) {
        return codec.issue(principal, rememberMe);
    }

    public AuthPrincipal parse(String token) {
        return codec.parse(token);
    }

    /**
     * 吊销 token：黑名单 TTL 取最长有效期，避免提前过期导致已吊销 token 重新可用。
     */
    public void revoke(String token) {
        AuthPrincipal principal = codec.parse(token);
        tokenBlacklist.revoke(principal.getTokenId(), rememberMeTtl);
    }
}
