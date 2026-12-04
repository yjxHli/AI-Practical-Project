package com.xjy.ai.job;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelQuota;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T258：配额月度统计与预警 Job 测试（AC-71）。
 * 月度 token 用量统计、达 80% 提醒管理员、达 100% 暂停非核心任务并显式提示（INV-10）。
 * Implements: spec.md#REQ-69、AC-71、INV-10；plan.md#4.4 定时任务 ④。
 */
@DisplayName("QuotaMonthlyJob 配额月度统计与预警（AC-71）")
class QuotaMonthlyJobTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-11-15T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final String MONTH = "2026-11";

    private ModelConfigMapper modelConfigMapper;
    private ModelQuotaMapper modelQuotaMapper;
    private QuotaGuard quotaGuard;
    private QuotaMonthlyJob job;

    @BeforeEach
    void setUp() {
        modelConfigMapper = mock(ModelConfigMapper.class);
        modelQuotaMapper = mock(ModelQuotaMapper.class);
        quotaGuard = mock(QuotaGuard.class);
        job = new QuotaMonthlyJob(modelConfigMapper, modelQuotaMapper, quotaGuard, CLOCK);
    }

    private static ModelConfig model(long id) {
        ModelConfig config = new ModelConfig();
        config.setModelId(id);
        config.setModelName("模型" + id);
        return config;
    }

    private static ModelQuota quota(Long quotaId, long modelId, String month, long amount) {
        ModelQuota quota = new ModelQuota();
        quota.setQuotaId(quotaId);
        quota.setModelId(modelId);
        quota.setQuotaMonth(month);
        quota.setMonthlyTokenQuota(amount);
        quota.setUsedTokens(0L);
        quota.setAlertThresholdPct(new BigDecimal("80"));
        quota.setNotifyMethod("IN_APP");
        return quota;
    }

    @Test
    @DisplayName("AC-71 月度统计：同步当月 Redis 用量；跨月沿用上期配额生成当月记录")
    void ac71_syncMonthlyUsageAndCarryOver() {
        ModelQuota current = quota(10L, 1L, MONTH, 1000L);
        ModelQuota previous = quota(9L, 2L, "2026-10", 2000L);
        when(modelConfigMapper.selectList(null)).thenReturn(List.of(model(1L), model(2L)));
        when(modelQuotaMapper.selectOne(any())).thenReturn(current, null);
        when(modelQuotaMapper.selectList(any())).thenReturn(List.of(previous));
        when(quotaGuard.currentUsedTokens(1L)).thenReturn(800L);
        when(quotaGuard.currentUsedTokens(2L)).thenReturn(100L);

        job.run();

        verify(modelQuotaMapper).updateById(current);
        assertThat(current.getUsedTokens()).isEqualTo(800L);
        ArgumentCaptor<ModelQuota> inserted = ArgumentCaptor.forClass(ModelQuota.class);
        verify(modelQuotaMapper).insert(inserted.capture());
        assertThat(inserted.getValue().getModelId()).isEqualTo(2L);
        assertThat(inserted.getValue().getQuotaMonth()).isEqualTo(MONTH);
        assertThat(inserted.getValue().getUsedTokens()).isEqualTo(100L);
        assertThat(inserted.getValue().getMonthlyTokenQuota()).isEqualTo(2000L);
        verify(quotaGuard).evaluateThreshold(1L);
        verify(quotaGuard).evaluateThreshold(2L);
    }

    @Test
    @DisplayName("AC-71 无任何配额配置的模型：跳过同步，不伪造记录")
    void ac71_noQuotaSkipped() {
        when(modelConfigMapper.selectList(null)).thenReturn(List.of(model(3L)));
        when(modelQuotaMapper.selectOne(any())).thenReturn(null);
        when(modelQuotaMapper.selectList(any())).thenReturn(List.of());
        when(quotaGuard.currentUsedTokens(3L)).thenReturn(0L);

        job.run();

        verify(modelQuotaMapper, never()).insert(any(ModelQuota.class));
        verify(modelQuotaMapper, never()).updateById(any(ModelQuota.class));
        verify(quotaGuard).evaluateThreshold(3L);
    }

    @ParameterizedTest(name = "已用 {0}/1000 tokens 时预警触发={1}")
    @CsvSource({"799, false", "800, true", "1000, true"})
    @DisplayName("AC-71 达 80% 预警阈值按配置通知管理员（边界断言）")
    void ac71_thresholdAlertBoundary(long used, boolean alert) {
        ModelQuotaMapper mapper = mock(ModelQuotaMapper.class);
        ModelConfigMapper configMapper = mock(ModelConfigMapper.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        MessagePublisher publisher = mock(MessagePublisher.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(configMapper.selectList(null)).thenReturn(List.of(model(1L)));
        ModelQuota quota = quota(10L, 1L, MONTH, 1000L);
        when(mapper.selectOne(any())).thenReturn(quota);
        when(valueOps.get("ai:quota:used:" + MONTH + ":1")).thenReturn(String.valueOf(used));
        when(valueOps.setIfAbsent("ai:quota:warned:" + MONTH + ":1", "1")).thenReturn(true);
        QuotaGuard realGuard = new QuotaGuard(mapper, configMapper, redisTemplate, publisher,
                new ObjectMapper(), CLOCK);
        QuotaMonthlyJob realJob = new QuotaMonthlyJob(configMapper, mapper, realGuard, CLOCK);

        realJob.run();

        verify(publisher, times(alert ? 1 : 0)).publish(eq(MqTopic.AUDIT_LOG), anyString(),
                anyString());
    }

    @ParameterizedTest(name = "已用 {0}/1000 tokens 时非核心任务被暂停={1}")
    @CsvSource({"999, false", "1000, true"})
    @DisplayName("AC-71 配额达 100% 暂停非核心任务并显式提示，核心任务不受影响（INV-10）")
    void ac71_quotaExhaustedBoundary(long used, boolean blocked) {
        ModelQuotaMapper mapper = mock(ModelQuotaMapper.class);
        ModelConfigMapper configMapper = mock(ModelConfigMapper.class);
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> valueOps = mock(ValueOperations.class);
        MessagePublisher publisher = mock(MessagePublisher.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
        when(mapper.selectOne(any())).thenReturn(quota(10L, 1L, MONTH, 1000L));
        when(valueOps.get("ai:quota:used:" + MONTH + ":1")).thenReturn(String.valueOf(used));
        QuotaGuard realGuard = new QuotaGuard(mapper, configMapper, redisTemplate, publisher,
                new ObjectMapper(), CLOCK);

        if (blocked) {
            assertThatThrownBy(() -> realGuard.checkAllowed(AiTaskKind.SKILL_TAGGING, 1L))
                    .isInstanceOfSatisfying(ApiException.class, ex ->
                            assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS));
        } else {
            realGuard.checkAllowed(AiTaskKind.SKILL_TAGGING, 1L);
        }
        // 核心任务始终不受配额影响。
        realGuard.checkAllowed(AiTaskKind.CORE, 1L);
    }
}
