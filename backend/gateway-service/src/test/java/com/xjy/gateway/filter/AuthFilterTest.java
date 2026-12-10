package com.xjy.gateway.filter;

import com.xjy.auth.UserHeaders;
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

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关 JWT 校验、黑名单即刻拒绝与用户上下文头上注入测试（T007）。
 * Implements: spec.md#REQ-01/REQ-02、AC-01、AC-02、AC-65；plan.md#1.4 AD-11。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class AuthFilterTest {

    private static final StubService USER = new StubService();
    private static final StubService DATA = new StubService();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        USER.start();
        DATA.start();
        registry.add("gateway.routes.user-service-uri", USER::uri);
        registry.add("gateway.routes.ai-service-uri", DATA::uri);
        registry.add("gateway.routes.data-service-uri", DATA::uri);
        registry.add("gateway.routes.curriculum-service-uri", DATA::uri);
        registry.add("auth.jwt.secret", () -> AuthTestTokens.SECRET);
        registry.add("auth.jwt.ttl", () -> "2h");
        registry.add("auth.jwt.remember-me-ttl", () -> "7d");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private ReactiveTokenBlacklist tokenBlacklist;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        blacklistStub().blacklisted = false;
        blacklistStub().revokedAt = 0L;
    }

    @AfterAll
    static void stopStubs() {
        USER.close();
        DATA.close();
    }

    @Test
    void ac01_validToken_injectsUserContextHeadersAndForwards() {
        client.get().uri("/api/v1/dashboard/overview")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        assertThat(DATA.lastPath()).isEqualTo("/api/v1/dashboard/overview");
        assertThat(DATA.header("X-User-Id")).isEqualTo(String.valueOf(AuthTestTokens.USER_ID));
        assertThat(UserHeaders.decodeValue(DATA.header("X-User-Roles"))).isEqualTo("数据分析员");
        assertThat(UserHeaders.decodeValue(DATA.header("X-Perm-Points"))).isEqualTo("数据导入,标签维护");
        assertThat(UserHeaders.decodeValue(DATA.header("X-Data-Scope"))).isEqualTo(AuthTestTokens.DATA_SCOPE);
        assertThat(DATA.header(TraceContext.HEADER_NAME)).isNotBlank();
    }

    @Test
    void ac33_brandStats_publicWithoutToken() {
        client.get().uri("/api/v1/brand/stats").exchange().expectStatus().isOk();

        assertThat(DATA.lastPath()).isEqualTo("/api/v1/brand/stats");
    }

    @Test
    void ac02_missingToken_returns401NormalizedResult() {
        client.get().uri("/api/v1/dashboard/overview").exchange()
                .expectStatus().isUnauthorized()
                .expectHeader().exists(TraceContext.HEADER_NAME)
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED")
                .jsonPath("$.traceId").isNotEmpty();
    }

    @Test
    void ac02_invalidToken_returns401NormalizedResult() {
        client.get().uri("/api/v1/dashboard/overview")
                .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-valid-token")
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void ac65_blacklistedToken_immediatelyRejected() {
        String bearer = AuthTestTokens.bearer();
        blacklistStub().blacklisted = true;

        client.get().uri("/api/v1/dashboard/overview")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void ac65_userRevokedToken_immediatelyRejected() {
        String bearer = AuthTestTokens.bearer();
        blacklistStub().revokedAt = System.currentTimeMillis();

        client.get().uri("/api/v1/dashboard/overview")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .exchange()
                .expectStatus().isUnauthorized()
                .expectBody()
                .jsonPath("$.code").isEqualTo("UNAUTHORIZED");
    }

    @Test
    void forgedUserHeaders_areOverwrittenByGateway() {
        client.get().uri("/api/v1/dashboard/overview")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .header("X-User-Id", "999")
                .header("X-User-Roles", "系统管理员")
                .header("X-Perm-Points", "账号管理")
                .header("X-Data-Scope", "全系统")
                .exchange()
                .expectStatus().isOk();

        assertThat(DATA.header("X-User-Id")).isEqualTo(String.valueOf(AuthTestTokens.USER_ID));
        assertThat(UserHeaders.decodeValue(DATA.header("X-User-Roles"))).isEqualTo("数据分析员");
        assertThat(UserHeaders.decodeValue(DATA.header("X-Perm-Points"))).isEqualTo("数据导入,标签维护");
        assertThat(UserHeaders.decodeValue(DATA.header("X-Data-Scope"))).isEqualTo(AuthTestTokens.DATA_SCOPE);
    }

    @Test
    void loginPath_isExemptFromJwtValidation() {
        client.post().uri("/api/v1/auth/login").exchange().expectStatus().isOk();

        assertThat(USER.lastPath()).isEqualTo("/api/v1/auth/login");
    }

    private MutableTokenBlacklist blacklistStub() {
        return (MutableTokenBlacklist) tokenBlacklist;
    }

    @TestConfiguration
    static class AuthFilterTestBeans {

        @Bean
        @Primary
        MutableTokenBlacklist mutableTokenBlacklist() {
            return new MutableTokenBlacklist();
        }

        @Bean
        @Primary
        CapturingMessagePublisher capturingMessagePublisher() {
            return new CapturingMessagePublisher();
        }

        @Bean
        @Primary
        RateLimitCounter permissiveRateLimitCounter() {
            return (key, window) -> Mono.just(1L);
        }
    }

    /**
     * 可变黑名单桩：模拟 Redis 黑名单命中/未命中（测试专用）。
     */
    static class MutableTokenBlacklist implements ReactiveTokenBlacklist {

        private volatile boolean blacklisted;
        private volatile long revokedAt;

        @Override
        public Mono<Boolean> isBlacklisted(String tokenId) {
            return Mono.just(blacklisted);
        }

        @Override
        public Mono<Long> userRevocationEpochMillis(long userId) {
            return revokedAt <= 0 ? Mono.empty() : Mono.just(revokedAt);
        }
    }
}
