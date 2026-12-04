package com.xjy.gateway.filter;

import com.xjy.gateway.config.RouteConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.net.InetSocketAddress;
import java.time.Duration;

/**
 * 网关限流过滤器：固定窗口计数，超阈值 429（含 traceId 与友好文案）；上传路由按元数据豁免。
 * Implements: plan.md#1.4 AD-06、plan.md#3.2；plan.md#4.2 限流阈值可配置。
 */
@Component
public class RateLimitFilter implements GlobalFilter, Ordered {

    private final RateLimitCounter rateLimitCounter;
    private final boolean enabled;
    private final long maxRequests;
    private final Duration window;

    public RateLimitFilter(RateLimitCounter rateLimitCounter,
                           @Value("${gateway.rate-limit.enabled:true}") boolean enabled,
                           @Value("${gateway.rate-limit.max-requests:100}") long maxRequests,
                           @Value("${gateway.rate-limit.window:1s}") Duration window) {
        if (maxRequests < 1) {
            throw new IllegalArgumentException("网关限流阈值必须 ≥1，当前=" + maxRequests);
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("网关限流窗口必须为正数，当前=" + window);
        }
        this.rateLimitCounter = rateLimitCounter;
        this.enabled = enabled;
        this.maxRequests = maxRequests;
        this.window = window;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        if (!enabled || isRateLimitExempt(exchange)) {
            return chain.filter(exchange);
        }
        return rateLimitCounter.increment(buildWindowKey(exchange), window)
                .flatMap(count -> count > maxRequests
                        ? Mono.<Void>error(new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS))
                        : chain.filter(exchange));
    }

    private boolean isRateLimitExempt(ServerWebExchange exchange) {
        Route route = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_ROUTE_ATTR);
        return route != null
                && Boolean.TRUE.equals(route.getMetadata().get(RouteConfig.META_RATE_LIMIT_EXEMPT));
    }

    private String buildWindowKey(ServerWebExchange exchange) {
        InetSocketAddress remoteAddress = exchange.getRequest().getRemoteAddress();
        String client = remoteAddress == null || remoteAddress.getAddress() == null
                ? "unknown" : remoteAddress.getAddress().getHostAddress();
        long windowSeconds = Math.max(1L, window.getSeconds());
        long bucket = System.currentTimeMillis() / 1000 / windowSeconds;
        return "gateway:rate:" + client + ":" + bucket;
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 5;
    }
}
