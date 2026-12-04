package com.xjy.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

/**
 * JWT 编解码：HS256 签发与校验，Claims 含角色/权限点/数据范围。
 * Implements: plan.md#1.4 AD-11；spec.md#REQ-01、AC-01、AC-65。
 */
public class JwtCodec {

    public static final String BLACKLIST_KEY_PREFIX = "auth:token:blacklist:";
    public static final String USER_REVOKED_KEY_PREFIX = "auth:user:revoked:";

    private static final String CLAIM_ACCOUNT_NAME = "accountName";
    private static final String CLAIM_ROLES = "roles";
    private static final String CLAIM_PERM_POINTS = "permPoints";
    private static final String CLAIM_DATA_SCOPE = "dataScope";

    private final SecretKey secretKey;
    private final Duration defaultTtl;
    private final Duration rememberMeTtl;

    public JwtCodec(String secret, Duration defaultTtl, Duration rememberMeTtl) {
        if (secret == null || secret.isBlank()) {
            throw new IllegalArgumentException("JWT 密钥未配置（auth.jwt.secret）");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.defaultTtl = defaultTtl;
        this.rememberMeTtl = rememberMeTtl;
    }

    public String issue(AuthPrincipal principal, boolean rememberMe) {
        Instant issuedAt = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(principal.getUserId()))
                .id(principal.getTokenId())
                .claim(CLAIM_ACCOUNT_NAME, principal.getAccountName())
                .claim(CLAIM_ROLES, principal.getRoles())
                .claim(CLAIM_PERM_POINTS, principal.getPermPoints())
                .claim(CLAIM_DATA_SCOPE, principal.getDataScope())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plus(ttlOf(rememberMe))))
                .signWith(secretKey, Jwts.SIG.HS256)
                .compact();
    }

    public AuthPrincipal parse(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(secretKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return new AuthPrincipal(
                Long.parseLong(claims.getSubject()),
                claims.get(CLAIM_ACCOUNT_NAME, String.class),
                stringList(claims, CLAIM_ROLES),
                stringList(claims, CLAIM_PERM_POINTS),
                claims.get(CLAIM_DATA_SCOPE, String.class),
                claims.getId(),
                claims.getIssuedAt() == null ? null : claims.getIssuedAt().toInstant());
    }

    public Duration ttlOf(boolean rememberMe) {
        return rememberMe ? rememberMeTtl : defaultTtl;
    }

    public static String blacklistKey(String tokenId) {
        return BLACKLIST_KEY_PREFIX + tokenId;
    }

    /**
     * 用户级吊销键：值为吊销时间戳（epoch millis），网关拒绝签发时间不晚于该时刻的 token。
     */
    public static String userRevokedKey(long userId) {
        return USER_REVOKED_KEY_PREFIX + userId;
    }

    private static List<String> stringList(Claims claims, String claimName) {
        Object value = claims.get(claimName);
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream().map(String::valueOf).toList();
    }
}
