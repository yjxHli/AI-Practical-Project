package com.xjy.gateway.filter;

import reactor.core.publisher.Mono;

import java.time.Duration;

/**
 * 限流计数器（反应式）：返回当前窗口内累计请求数。
 * Implements: plan.md#1.4 AD-06；plan.md#3.2 网关限流。
 */
@FunctionalInterface
public interface RateLimitCounter {

    Mono<Long> increment(String key, Duration window);
}
