package com.xjy.data.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.trace.TraceContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 看板响应缓存过滤器测试：仅缓存 GET /api/v1/dashboard/**，命中回放并刷新 traceId，写回版本化键。
 * Implements: plan.md#4.3 性能保障（Redis 热点缓存）、NFR-03。
 */
class DashboardResponseCacheFilterTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final DashboardResponseCacheFilter filter =
            new DashboardResponseCacheFilter(redisTemplate, objectMapper);

    @AfterEach
    void clearTrace() {
        TraceContext.clear();
    }

    @Test
    void cachesSuccessfulDashboardGetAndReplaysWithCurrentTraceId() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(DashboardResponseCacheFilter.VERSION_KEY)).thenReturn("7");
        String key = "dashboard:http:v7:/api/v1/dashboard/job-demand?periodType=QUARTER&periodValue=2026Q4";
        when(valueOps.get(key)).thenReturn("{\"code\":\"0\",\"message\":\"ok\",\"traceId\":\"old\",\"data\":{}}");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard/job-demand");
        request.setQueryString("periodType=QUARTER&periodValue=2026Q4");
        MockHttpServletResponse response = new MockHttpServletResponse();
        TraceContext.set("new-trace");

        filter.doFilter(request, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentType()).contains("application/json");
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("\"traceId\":\"new-trace\"");
    }

    @Test
    void cachesMissResponseForSixtySeconds() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(DashboardResponseCacheFilter.VERSION_KEY)).thenReturn(null);
        when(valueOps.get(anyString())).thenReturn(null);
        TraceContext.set("trace-1");

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard/skill-heat");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain(new MockServlet(objectMapper));

        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getContentAsString(StandardCharsets.UTF_8)).contains("\"code\":\"0\"");
        verify(valueOps).set(eq("dashboard:http:v0:/api/v1/dashboard/skill-heat"), anyString(),
                eq(DashboardResponseCacheFilter.TTL));
    }

    @Test
    void usesShorterTtlForDataQualityCard() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(DashboardResponseCacheFilter.VERSION_KEY)).thenReturn("0");
        when(valueOps.get(anyString())).thenReturn(null);

        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/dashboard/data-quality");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, new MockFilterChain(new MockServlet(objectMapper)));

        verify(valueOps).set(eq("dashboard:http:v0:/api/v1/dashboard/data-quality"), anyString(),
                eq(DashboardResponseCacheFilter.DATA_QUALITY_TTL));
    }

    @Test
    void coalescesConcurrentMissesIntoSingleBackendCall() throws Exception {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(valueOps.get(DashboardResponseCacheFilter.VERSION_KEY)).thenReturn("0");
        when(valueOps.get(anyString())).thenReturn(null);
        CountingServlet servlet = new CountingServlet(objectMapper);
        MockHttpServletRequest first = new MockHttpServletRequest("GET", "/api/v1/dashboard/job-demand");
        MockHttpServletRequest second = new MockHttpServletRequest("GET", "/api/v1/dashboard/job-demand");
        MockHttpServletResponse firstResponse = new MockHttpServletResponse();
        MockHttpServletResponse secondResponse = new MockHttpServletResponse();

        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var start = new java.util.concurrent.CountDownLatch(1);
            var firstTask = pool.submit(() -> {
                start.await();
                filter.doFilter(first, firstResponse, new MockFilterChain(servlet));
                return null;
            });
            var secondTask = pool.submit(() -> {
                start.await();
                filter.doFilter(second, secondResponse, new MockFilterChain(servlet));
                return null;
            });
            start.countDown();
            firstTask.get();
            secondTask.get();
        } finally {
            pool.shutdownNow();
        }

        assertThat(servlet.invocations.get()).as("同 key 并发只回源一次").isEqualTo(1);
        assertThat(firstResponse.getContentAsString(StandardCharsets.UTF_8)).contains("\"code\":\"0\"");
        assertThat(secondResponse.getContentAsString(StandardCharsets.UTF_8)).contains("\"code\":\"0\"");
    }

    @Test
    void skipsNonDashboardAndNonGetRequests() {
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/v1/dashboard/export"))).isTrue();
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/v1/reports"))).isTrue();
        assertThat(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/v1/dashboard/job-demand"))).isFalse();
    }

    /** 统计回源次数的模拟控制器，写入延迟用于让并发请求进入合并等待。 */
    private static final class CountingServlet extends jakarta.servlet.http.HttpServlet {
        private final ObjectMapper objectMapper;
        private final AtomicInteger invocations = new AtomicInteger();

        private CountingServlet(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected void doGet(jakarta.servlet.http.HttpServletRequest req,
                             jakarta.servlet.http.HttpServletResponse resp) throws java.io.IOException {
            invocations.incrementAndGet();
            try {
                Thread.sleep(100);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            resp.setContentType("application/json;charset=UTF-8");
            java.util.Map<String, Object> payload = new java.util.LinkedHashMap<>();
            payload.put("code", "0");
            payload.put("message", "ok");
            payload.put("traceId", TraceContext.currentTraceId());
            payload.put("data", java.util.Map.of());
            resp.getWriter().write(objectMapper.writeValueAsString(payload));
        }
    }

    /** 模拟控制器：向包装后的响应写入统一 Result JSON。 */
    private static final class MockServlet extends jakarta.servlet.http.HttpServlet {        private final ObjectMapper objectMapper;

        private MockServlet(ObjectMapper objectMapper) {
            this.objectMapper = objectMapper;
        }

        @Override
        protected void doGet(jakarta.servlet.http.HttpServletRequest req,
                             jakarta.servlet.http.HttpServletResponse resp) throws java.io.IOException {
            resp.setContentType("application/json;charset=UTF-8");
            resp.getWriter().write(objectMapper.writeValueAsString(
                    new java.util.LinkedHashMap<String, Object>() {{
                        put("code", "0");
                        put("message", "ok");
                        put("traceId", TraceContext.currentTraceId());
                        put("data", java.util.Map.of("distinctTagCount", 180));
                    }}));
        }
    }
}
