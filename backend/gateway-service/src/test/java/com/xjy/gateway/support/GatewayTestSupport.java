package com.xjy.gateway.support;

import com.xjy.gateway.filter.RateLimitCounter;
import com.xjy.gateway.filter.ReactiveTokenBlacklist;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import reactor.core.publisher.Mono;

/**
 * 网关测试公共替身：消息发送捕获、放行限流、放行黑名单（测试专用）。
 */
@TestConfiguration
public class GatewayTestSupport {

    @Bean
    @Primary
    public CapturingMessagePublisher capturingMessagePublisher() {
        return new CapturingMessagePublisher();
    }

    @Bean
    @Primary
    public RateLimitCounter permissiveRateLimitCounter() {
        return (key, window) -> Mono.just(1L);
    }

    @Bean
    @Primary
    public ReactiveTokenBlacklist allowAllTokenBlacklist() {
        return tokenId -> Mono.just(false);
    }
}
