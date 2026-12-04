package com.xjy.data.stats;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.Duration;
import java.util.function.Supplier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 看板热点缓存：按筛选组合（周期/区域/行业/岗位族）缓存统计结果，Redis 短 TTL 兜底。
 * 失效策略=版本键递增：导入/判重/标签变更后调用 {@link #invalidate()}，旧版本缓存不再命中并由 TTL 回收。
 * 缓存不改变统计口径：命中直接反序列化返回，与直查结果一致。
 * Implements: plan.md#4.3 性能保障、#1.4 AD-06；spec.md#NFR-03。
 */
@Component
public class DashboardCache {

    static final Duration TTL = Duration.ofSeconds(60);
    public static final String VERSION_KEY = "dashboard:cache:version";
    private static final String KEY_PREFIX = "dashboard:cache:";
    private static final String ALL = "ALL";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public DashboardCache(StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    /** 读缓存，未命中执行 loader 并写入短 TTL；缓存内容与直查结果同构。 */
    public <T> T getOrLoad(String card, String variant, DashboardFilter filter, Class<T> type,
                           Supplier<T> loader) {
        String key = key(card, variant, filter);
        String cached = redisTemplate.opsForValue().get(key);
        if (cached != null) {
            return deserialize(cached, type);
        }
        T value = loader.get();
        if (value == null) {
            return null;
        }
        redisTemplate.opsForValue().set(key, serialize(value), TTL);
        return value;
    }

    /** 导入入库/判重/标签变更后失效：版本递增使全部旧筛选组合缓存不可命中。 */
    public void invalidate() {
        redisTemplate.opsForValue().increment(VERSION_KEY);
    }

    private String key(String card, String variant, DashboardFilter filter) {
        return KEY_PREFIX + "v" + version() + ":" + card + ":"
            + orAll(variant) + ":" + signature(filter);
    }

    private String version() {
        String version = redisTemplate.opsForValue().get(VERSION_KEY);
        return version == null || version.isBlank() ? "0" : version;
    }

    private static String signature(DashboardFilter filter) {
        return filter.periodType() + ":" + filter.periodValue() + ":"
            + orAll(filter.region()) + ":" + orAll(filter.industry()) + ":"
            + orAll(filter.jobFamily());
    }

    private static String orAll(String value) {
        return value == null || value.isBlank() ? ALL : value.trim();
    }

    private String serialize(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                "看板缓存序列化失败：" + ex.getOriginalMessage());
        }
    }

    private <T> T deserialize(String cached, Class<T> type) {
        try {
            return objectMapper.readValue(cached, type);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                "看板缓存反序列化失败：" + ex.getOriginalMessage());
        }
    }
}
