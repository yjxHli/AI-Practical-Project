package com.xjy.data.config;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xjy.data.stats.DashboardCache;
import com.xjy.trace.TraceContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 看板响应级缓存：GET /api/v1/dashboard/** 的筛选组合结果缓存 5 分钟，
 * 复用 {@link DashboardCache} 的版本键（导入/判重/标签变更后版本递增，旧键自然失效）。
 * 命中时回放响应体并用当前请求 traceId 覆盖，保证诊断可追溯；非 GET/非看板请求直接放行。
 * Implements: plan.md#4.3 性能保障（Redis 热点缓存）、#1.4 AD-06；spec.md#NFR-03。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class DashboardResponseCacheFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(DashboardResponseCacheFilter.class);
    static final Duration TTL = Duration.ofMinutes(5);
    /** 数据覆盖与质量卡含最近导入状态，缩短 TTL 降低状态滞后。 */
    static final Duration DATA_QUALITY_TTL = Duration.ofSeconds(30);
    /** 同 key 并发回源等待上限：等待首个请求结果，避免缓存击穿。 */
    static final long COALESCE_WAIT_SECONDS = 10;
    static final String VERSION_KEY = DashboardCache.VERSION_KEY;
    private static final String CACHE_PREFIX = "dashboard:http:v";
    private static final String DASHBOARD_PREFIX = "/api/v1/dashboard/";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    /** 同 key 回源合并：并发未命中时仅首个请求查询数据库，其余等待并复用结果。 */
    private final ConcurrentHashMap<String, CompletableFuture<String>> inFlight =
            new ConcurrentHashMap<>();

    public DashboardResponseCacheFilter(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"GET".equalsIgnoreCase(request.getMethod())
                || !request.getRequestURI().startsWith(DASHBOARD_PREFIX);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String key = cacheKey(request);
        String cached = null;
        try {
            cached = redisTemplate.opsForValue().get(key);
        } catch (RuntimeException ex) {
            log.warn("看板响应缓存读取失败，本次直查数据库 key={}", key, ex);
        }
        if (cached != null) {
            writeCached(cached, response);
            return;
        }

        CompletableFuture<String> mine = new CompletableFuture<>();
        CompletableFuture<String> existing = inFlight.putIfAbsent(key, mine);
        if (existing != null) {
            String shared = awaitInFlight(existing, key);
            if (shared != null) {
                writeCached(shared, response);
                return;
            }
            // 等待超时或首个请求失败：退化为本次独立回源（不占用合并槽）
        }

        boolean owner = existing == null;
        try {
            ContentCachingResponseWrapper wrapper = new ContentCachingResponseWrapper(response);
            filterChain.doFilter(request, wrapper);
            byte[] body = wrapper.getContentAsByteArray();
            String contentType = wrapper.getContentType();
            String bodyText = new String(body, StandardCharsets.UTF_8);
            boolean cacheable = wrapper.getStatus() == HttpServletResponse.SC_OK && body.length > 0
                    && contentType != null && contentType.contains("application/json");
            if (cacheable) {
                try {
                    redisTemplate.opsForValue().set(key, bodyText, ttlFor(request.getRequestURI()));
                } catch (RuntimeException ex) {
                    log.warn("看板响应缓存写入失败，本次结果不回填 key={}", key, ex);
                }
            }
            if (owner) {
                mine.complete(cacheable ? bodyText : null);
            }
            wrapper.copyBodyToResponse();
        } catch (ServletException | IOException | RuntimeException ex) {
            if (owner) {
                mine.completeExceptionally(ex);
            }
            throw ex;
        } finally {
            if (owner) {
                inFlight.remove(key, mine);
            }
        }
    }

    private String awaitInFlight(CompletableFuture<String> future, String key) {
        try {
            return future.get(COALESCE_WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException | TimeoutException ex) {
            log.warn("看板缓存回源合并等待失败，退化为独立回源 key={}", key);
            return null;
        }
    }

    private String cacheKey(HttpServletRequest request) {
        String version;
        try {
            version = redisTemplate.opsForValue().get(VERSION_KEY);
        } catch (RuntimeException ex) {
            log.warn("看板缓存版本读取失败，使用本地版本 0", ex);
            version = null;
        }
        String current = version == null || version.isBlank() ? "0" : version;
        String query = request.getQueryString();
        return CACHE_PREFIX + current + ":" + request.getRequestURI()
                + (query == null || query.isBlank() ? "" : "?" + query);
    }

    private Duration ttlFor(String uri) {
        return uri.endsWith("/data-quality") ? DATA_QUALITY_TTL : TTL;
    }

    private void writeCached(String cached, HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_OK);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(refreshTraceId(cached));
    }

    /** 缓存体回放时以当前 traceId 覆盖，避免把上一次请求的链路标识返回给当前调用方。 */
    private String refreshTraceId(String cached) {
        String traceId = TraceContext.currentTraceId();
        if (traceId == null || traceId.isBlank()) {
            return cached;
        }
        try {
            JsonNode node = objectMapper.readTree(cached);
            if (node instanceof ObjectNode objectNode) {
                objectNode.put("traceId", traceId);
                return objectMapper.writeValueAsString(objectNode);
            }
        } catch (IOException ignored) {
            // 非 JSON 缓存体原样返回，不阻断看板读取
        }
        return cached;
    }
}
