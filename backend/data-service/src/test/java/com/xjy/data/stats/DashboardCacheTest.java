package com.xjy.data.stats;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

/**
 * T174 看板热点缓存测试（基础设施守护类，无直接 AC）。
 * 筛选组合维度热点缓存：Redis 短 TTL + 变更失效（导入/判重/标签变更触发版本递增）；
 * 缓存命中与直查结果一致，不改变统计口径。
 * Implements: plan.md#4.3 性能保障、#1.4 AD-06；spec.md#NFR-03。
 */
@DisplayName("DashboardCache 看板热点缓存（NFR-03/AD-06）")
class DashboardCacheTest {

  private static final Duration TTL = Duration.ofSeconds(60);
  private static final String VERSION_KEY = "dashboard:cache:version";

  private StringRedisTemplate redisTemplate;
  private ValueOperations<String, String> valueOperations;
  private ObjectMapper objectMapper;
  private DashboardCache cache;

  @BeforeEach
  @SuppressWarnings("unchecked")
  void setUp() {
    redisTemplate = mock(StringRedisTemplate.class);
    valueOperations = mock(ValueOperations.class);
    when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    objectMapper = new ObjectMapper();
    cache = new DashboardCache(redisTemplate, objectMapper);
  }

  @Test
  @DisplayName("NFR-03 缓存命中直接返回，且与直查结果一致（不改变统计口径）")
  void cacheHitReturnsSameResultWithoutLoading() throws Exception {
    JobDemandCardVO direct = card();
    when(valueOperations.get(VERSION_KEY)).thenReturn("0");
    when(valueOperations.get(startsWith("dashboard:cache:v0:job-demand")))
        .thenReturn(objectMapper.writeValueAsString(direct));
    AtomicInteger loads = new AtomicInteger();

    JobDemandCardVO result = cache.getOrLoad("job-demand", null, filter("2026Q3"),
        JobDemandCardVO.class, () -> {
          loads.incrementAndGet();
          return direct;
        });

    assertThat(result).isEqualTo(direct);
    assertThat(loads).hasValue(0);
  }

  @Test
  @DisplayName("NFR-03 缓存未命中执行直查并写入短 TTL 缓存")
  void cacheMissLoadsAndStoresWithShortTtl() {
    JobDemandCardVO direct = card();
    when(valueOperations.get(VERSION_KEY)).thenReturn(null);
    when(valueOperations.get(startsWith("dashboard:cache:v0:"))).thenReturn(null);

    JobDemandCardVO result = cache.getOrLoad("job-demand", null, filter("2026Q3"),
        JobDemandCardVO.class, () -> direct);

    assertThat(result).isEqualTo(direct);
    verify(valueOperations).set(startsWith("dashboard:cache:v0:job-demand"), anyString(), eq(TTL));
  }

  @Test
  @DisplayName("NFR-03 导入/判重/标签变更失效：版本递增使旧缓存不可命中")
  void invalidateBumpsVersionAndForcesReload() {
    when(valueOperations.increment(VERSION_KEY)).thenReturn(1L);

    cache.invalidate();

    verify(valueOperations).increment(VERSION_KEY);

    when(valueOperations.get(VERSION_KEY)).thenReturn("1");
    when(valueOperations.get(startsWith("dashboard:cache:v1:"))).thenReturn(null);
    JobDemandCardVO direct = card();

    cache.getOrLoad("job-demand", null, filter("2026Q3"), JobDemandCardVO.class, () -> direct);

    verify(valueOperations).set(startsWith("dashboard:cache:v1:job-demand"), anyString(), eq(TTL));
  }

  @Test
  @DisplayName("NFR-03 筛选组合维度隔离：不同周期/区域/行业/岗位族使用不同缓存键")
  void differentFilterCombinationsUseDifferentKeys() {
    when(valueOperations.get(VERSION_KEY)).thenReturn(null);
    when(valueOperations.get(startsWith("dashboard:cache:v0:"))).thenReturn(null);
    AtomicInteger loads = new AtomicInteger();

    cache.getOrLoad("job-demand", null, filter("2026Q3"), JobDemandCardVO.class,
        () -> { loads.incrementAndGet(); return card(); });
    cache.getOrLoad("job-demand", null, filter("2026Q4"), JobDemandCardVO.class,
        () -> { loads.incrementAndGet(); return card(); });

    assertThat(loads).hasValue(2);
    ArgumentCaptor<String> keys = ArgumentCaptor.forClass(String.class);
    verify(valueOperations, times(2)).set(keys.capture(), anyString(), any(Duration.class));
    assertThat(keys.getAllValues()).doesNotHaveDuplicates();
    assertThat(keys.getAllValues()).allMatch(key -> key.startsWith("dashboard:cache:v0:job-demand"));
  }

  private static JobDemandCardVO card() {
    return new JobDemandCardVO(
        1200,
        ChangeRate.computable(20.0),
        ChangeRate.notComputable(),
        List.of(new JobDemandCardVO.TrendPoint("07-01", 10)),
        "去重职位数");
  }

  private static DashboardFilter filter(String periodValue) {
    return new DashboardFilter(DashboardFilter.PeriodType.QUARTER, periodValue,
        "江苏省", "互联网", "SOFTWARE_RD");
  }
}
