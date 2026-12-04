package com.xjy.gateway.filter;

import com.xjy.gateway.support.AuthTestTokens;
import com.xjy.gateway.support.CapturingMessagePublisher;
import com.xjy.gateway.support.StubService;
import com.xjy.trace.TraceContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关限流测试（T009）：超阈值 429（含 traceId 与友好文案）、上传路径豁免。
 * Implements: plan.md#1.4 AD-06、plan.md#3.2；spec.md#NFR-02（并发约束配套限流）。
 * （基础设施守护类，无直接 AC）
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RateLimitFilterTest {

    private static final StubService DATA = new StubService();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        DATA.start();
        registry.add("gateway.routes.user-service-uri", DATA::uri);
        registry.add("gateway.routes.ai-service-uri", DATA::uri);
        registry.add("gateway.routes.data-service-uri", DATA::uri);
        registry.add("gateway.routes.curriculum-service-uri", DATA::uri);
        registry.add("auth.jwt.secret", () -> AuthTestTokens.SECRET);
        registry.add("gateway.rate-limit.max-requests", () -> "2");
        registry.add("gateway.rate-limit.window", () -> "1s");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private RateLimitCounter rateLimitCounter;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        stub().fixedValue = 1L;
        stub().keys.clear();
    }

    @AfterAll
    static void stopStubs() {
        DATA.close();
    }

    @Test
    void overThreshold_returns429NormalizedResultWithTraceId() {
        stub().fixedValue = 3L;

        client.get().uri("/api/v1/brand/stats")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isEqualTo(429)
                .expectHeader().exists(TraceContext.HEADER_NAME)
                .expectBody()
                .jsonPath("$.code").isEqualTo("TOO_MANY_REQUESTS")
                .jsonPath("$.message").isNotEmpty()
                .jsonPath("$.traceId").isNotEmpty();
    }

    @Test
    void withinThreshold_forwardsToDownstream() {
        client.get().uri("/api/v1/brand/stats")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        assertThat(DATA.lastPath()).isEqualTo("/api/v1/brand/stats");
    }

    @Test
    void uploadPath_isExemptFromRateLimit() {
        stub().fixedValue = 99L;

        client.put().uri("/api/v1/imports/upload/chunk")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        assertThat(DATA.lastPath()).isEqualTo("/api/v1/imports/upload/chunk");
        assertThat(stub().keys).isEmpty();
    }

    private StubRateLimitCounter stub() {
        return (StubRateLimitCounter) rateLimitCounter;
    }

    @TestConfiguration
    static class RateLimitTestBeans {

        @Bean
        @Primary
        CapturingMessagePublisher capturingMessagePublisher() {
            return new CapturingMessagePublisher();
        }

        @Bean
        @Primary
        RateLimitCounter stubRateLimitCounter() {
            return new StubRateLimitCounter();
        }

        @Bean
        @Primary
        ReactiveTokenBlacklist allowAllTokenBlacklist() {
            return tokenId -> Mono.just(false);
        }
    }

    /**
     * 可控限流计数桩：fixedValue ≥ 0 时固定返回，否则按自增计数（测试专用）。
     */
    static class StubRateLimitCounter implements RateLimitCounter {

        private final AtomicLong counter = new AtomicLong();
        final List<String> keys = new CopyOnWriteArrayList<>();
        volatile long fixedValue = -1L;

        @Override
        public Mono<Long> increment(String key, Duration window) {
            keys.add(key);
            return Mono.just(fixedValue >= 0 ? fixedValue : counter.incrementAndGet());
        }
    }
}
