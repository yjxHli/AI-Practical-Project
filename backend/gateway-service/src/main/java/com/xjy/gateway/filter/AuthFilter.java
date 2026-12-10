package com.xjy.gateway.filter;

import com.xjy.auth.AuthPrincipal;
import com.xjy.auth.JwtCodec;
import com.xjy.auth.UserHeaders;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 网关 JWT 校验：登录接口除外；无效/黑名单 token 一律 401；通过后覆盖注入用户上下文头。
 * Implements: plan.md#1.4 AD-11；plan.md#3.2 网关注入头；
 * spec.md#REQ-01/REQ-02、AC-01、AC-02、AC-65。
 */
@Component
public class AuthFilter implements GlobalFilter, Ordered {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String LOGIN_PATH = "/api/v1/auth/login";
    /** 登录页品牌统计为公开只读聚合数据，未登录也须可访问（REQ-28/AC-33）。 */
    private static final String BRAND_STATS_PATH = "/api/v1/brand/";

    private final JwtCodec jwtCodec;
    private final ReactiveTokenBlacklist tokenBlacklist;

    public AuthFilter(@Value("${auth.jwt.secret}") String secret,
                      @Value("${auth.jwt.ttl:2h}") Duration ttl,
                      @Value("${auth.jwt.remember-me-ttl:7d}") Duration rememberMeTtl,
                      ReactiveTokenBlacklist tokenBlacklist) {
        this.jwtCodec = new JwtCodec(secret, ttl, rememberMeTtl);
        this.tokenBlacklist = tokenBlacklist;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        String path = exchange.getRequest().getURI().getPath();
        if (LOGIN_PATH.equals(path) || path.startsWith(BRAND_STATS_PATH)) {
            return chain.filter(exchange);
        }
        String authorization = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return unauthorized();
        }
        AuthPrincipal principal;
        try {
            principal = jwtCodec.parse(authorization.substring(BEARER_PREFIX.length()));
        } catch (JwtException | IllegalArgumentException ex) {
            return unauthorized();
        }
        return tokenBlacklist.isBlacklisted(principal.getTokenId())
                .flatMap(blacklisted -> Boolean.TRUE.equals(blacklisted)
                        ? unauthorized()
                        : tokenBlacklist.userRevocationEpochMillis(principal.getUserId())
                        .defaultIfEmpty(0L)
                        .flatMap(revokedAt -> isRevoked(principal, revokedAt)
                                ? unauthorized()
                                : chain.filter(injectUserContext(exchange, principal))));
    }

    /**
     * 用户级吊销判定：停用/强制下线/密码重置后，签发时间不晚于吊销时刻的 token 全部失效。
     */
    private static boolean isRevoked(AuthPrincipal principal, long revokedAt) {
        if (revokedAt <= 0) {
            return false;
        }
        if (principal.getIssuedAt() == null) {
            return true;
        }
        return principal.getIssuedAt().toEpochMilli() <= revokedAt;
    }

    private ServerWebExchange injectUserContext(ServerWebExchange exchange, AuthPrincipal principal) {
        return exchange.mutate()
                .request(builder -> builder.headers(headers -> {
                    headers.set(UserHeaders.USER_ID, String.valueOf(principal.getUserId()));
                    headers.set(UserHeaders.USER_ROLES, encodeValues(principal.getRoles()));
                    headers.set(UserHeaders.PERM_POINTS, encodeValues(principal.getPermPoints()));
                    headers.set(UserHeaders.DATA_SCOPE, UserHeaders.encodeValue(principal.getDataScope()));
                }))
                .build();
    }

    private static String encodeValues(List<String> values) {
        return values.stream().map(UserHeaders::encodeValue).collect(Collectors.joining(","));
    }

    private Mono<Void> unauthorized() {
        return Mono.error(new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 10;
    }
}
