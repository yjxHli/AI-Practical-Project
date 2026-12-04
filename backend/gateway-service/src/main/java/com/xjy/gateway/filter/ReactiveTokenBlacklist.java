package com.xjy.gateway.filter;

import reactor.core.publisher.Mono;

/**
 * token 黑名单查询（反应式）：命中即拒绝，不缓存判定结果。
 * Implements: plan.md#1.4 AD-11；spec.md#AC-65。
 */
public interface ReactiveTokenBlacklist {

    Mono<Boolean> isBlacklisted(String tokenId);

    /**
     * 用户级吊销时间戳（epoch millis）；无吊销记录时返回空。
     */
    default Mono<Long> userRevocationEpochMillis(long userId) {
        return Mono.empty();
    }
}
