package com.xjy.gateway;

import com.xjy.gateway.support.AuthTestTokens;
import com.xjy.gateway.support.GatewayTestSupport;
import com.xjy.gateway.support.StubService;
import com.xjy.trace.TraceContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关路由与横切契约测试（T005）。
 * Implements: plan.md#3.2 网关路由与横切策略；plan.md#1.4 AD-02。
 * （基础设施守护类，无直接 AC）
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(GatewayTestSupport.class)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class GatewayRouteTest {

    private static final StubService USER = new StubService();
    private static final StubService AI = new StubService();
    private static final StubService DATA = new StubService();
    private static final StubService CURRICULUM = new StubService();

    @DynamicPropertySource
    static void gatewayRouteUris(DynamicPropertyRegistry registry) {
        USER.start();
        AI.start();
        DATA.start();
        CURRICULUM.start();
        registry.add("gateway.routes.user-service-uri", USER::uri);
        registry.add("gateway.routes.ai-service-uri", AI::uri);
        registry.add("gateway.routes.data-service-uri", DATA::uri);
        registry.add("gateway.routes.curriculum-service-uri", CURRICULUM::uri);
        registry.add("auth.jwt.secret", () -> AuthTestTokens.SECRET);
        registry.add("auth.jwt.ttl", () -> "2h");
        registry.add("auth.jwt.remember-me-ttl", () -> "7d");
    }

    @LocalServerPort
    private int port;

    @Autowired
    private RouteLocator routeLocator;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
    }

    @AfterAll
    static void stopStubs() {
        USER.close();
        AI.close();
        DATA.close();
        CURRICULUM.close();
    }

    @ParameterizedTest(name = "路由前缀 {0}")
    @MethodSource("routeTable")
    @Order(1)
    void routes_forwardByPrefixGroup_toOwningService(String path, StubService target) {
        client.get().uri(path)
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();
        assertThat(target.lastPath()).isEqualTo(path);
    }

    private static Stream<Arguments> routeTable() {
        return Stream.of(
                // user-service 前缀组
                Arguments.of("/api/v1/auth/login", USER),
                Arguments.of("/api/v1/admin/accounts/1", USER),
                Arguments.of("/api/v1/admin/approvals/1", USER),
                Arguments.of("/api/v1/admin/params/skill.weight", USER),
                Arguments.of("/api/v1/admin/permission-matrix", USER),
                Arguments.of("/api/v1/audit/logs", USER),
                // ai-service 前缀组
                Arguments.of("/api/v1/admin/models/1", AI),
                // data-service 前缀组（含上传路径）
                Arguments.of("/api/v1/imports/tasks", DATA),
                Arguments.of("/api/v1/imports/upload/init", DATA),
                Arguments.of("/api/v1/data/records/1", DATA),
                Arguments.of("/api/v1/dashboard/job-demand", DATA),
                Arguments.of("/api/v1/analysis/skill-heat", DATA),
                Arguments.of("/api/v1/suggestions/1", DATA),
                Arguments.of("/api/v1/reports/annual", DATA),
                Arguments.of("/api/v1/achievements", DATA),
                Arguments.of("/api/v1/skill-tags/1", DATA),
                Arguments.of("/api/v1/brand/stats", DATA),
                Arguments.of("/api/v1/records/manual", DATA),
                Arguments.of("/api/v1/collect-tasks", DATA),
                Arguments.of("/api/v1/quality/rules", DATA),
                Arguments.of("/api/v1/global/search", DATA),
                // curriculum-service 前缀组
                Arguments.of("/api/v1/course-systems/1", CURRICULUM),
                Arguments.of("/api/v1/courses/1", CURRICULUM),
                Arguments.of("/api/v1/skill-points/1", CURRICULUM),
                Arguments.of("/api/v1/course-updates/1", CURRICULUM));
    }

    @Test
    @Order(2)
    void routeTable_matchesPlanAndUploadRouteIsRateLimitExempt() {
        List<Route> routes = routeLocator.getRoutes().collectList().block();
        assertThat(routes).isNotNull();
        assertThat(routes).extracting(Route::getId)
                .containsExactlyInAnyOrder("user-service", "ai-service",
                        "data-service-imports-upload", "data-service", "curriculum-service");
        Route uploadRoute = routes.stream()
                .filter(route -> Boolean.TRUE.equals(route.getMetadata().get("rate-limit-exempt")))
                .findFirst()
                .orElseThrow();
        assertThat(uploadRoute.getId()).isEqualTo("data-service-imports-upload");
    }

    @Test
    @Order(3)
    void traceId_isGeneratedAndPropagatedToDownstreamAndResponse() {
        String traceId = client.get().uri("/api/v1/brand/stats")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk()
                .expectHeader().exists(TraceContext.HEADER_NAME)
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(TraceContext.HEADER_NAME);
        assertThat(traceId).isNotBlank();
        assertThat(DATA.lastTraceId()).isEqualTo(traceId);
    }

    @Test
    @Order(4)
    void traceId_fromIncomingHeaderIsReused() {
        client.get().uri("/api/v1/brand/stats")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .header(TraceContext.HEADER_NAME, "trace-fixed-0001")
                .exchange()
                .expectStatus().isOk()
                .expectHeader().valueEquals(TraceContext.HEADER_NAME, "trace-fixed-0001");
        assertThat(DATA.lastTraceId()).isEqualTo("trace-fixed-0001");
    }

    @Test
    @Order(5)
    void unknownPath_isNormalizedTo404ResultWithTraceId() {
        client.get().uri("/api/v1/not-exists").exchange()
                .expectStatus().isNotFound()
                .expectHeader().exists(TraceContext.HEADER_NAME)
                .expectBody()
                .jsonPath("$.code").isEqualTo("NOT_FOUND")
                .jsonPath("$.message").isNotEmpty()
                .jsonPath("$.traceId").isNotEmpty();
    }

    @Test
    @Order(99)
    void downstreamUnavailable_isNormalizedTo503ResultWithTraceId() {
        CURRICULUM.close();
        client.get().uri("/api/v1/courses/1")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isEqualTo(503)
                .expectHeader().exists(TraceContext.HEADER_NAME)
                .expectBody()
                .jsonPath("$.code").isEqualTo("SERVICE_UNAVAILABLE")
                .jsonPath("$.traceId").isNotEmpty();
    }
}
