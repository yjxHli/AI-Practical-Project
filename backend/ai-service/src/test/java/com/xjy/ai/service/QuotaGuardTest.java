package com.xjy.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelQuota;
import com.xjy.ai.model.QuotaCommand;
import com.xjy.ai.model.QuotaVO;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用量配额与拦截测试（T113）。
 * Implements: spec.md#REQ-69、AC-71、INV-10、ASM-12；plan.md#1.2 UH-10；
 * db-design.md#TABLE-10 model_quota。
 */
class QuotaGuardTest {

    private static final long MODEL_ID = 1L;
    private static final String MONTH = "2026-11";
    private static final String USED_KEY = "ai:quota:used:" + MONTH + ":" + MODEL_ID;
    private static final String WARN_KEY = "ai:quota:warned:" + MONTH + ":" + MODEL_ID;

    private final ModelQuotaMapper modelQuotaMapper = mock(ModelQuotaMapper.class);
    private final ModelConfigMapper modelConfigMapper = mock(ModelConfigMapper.class);
    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOps = mock(ValueOperations.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-28T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final QuotaGuard quotaGuard = new QuotaGuard(modelQuotaMapper, modelConfigMapper,
            redisTemplate, messagePublisher, objectMapper, clock);

    @BeforeEach
    void stubRedis() {
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @ParameterizedTest
    @EnumSource(value = AiTaskKind.class,
            names = {"SKILL_TAGGING", "SYNONYM_ANALYSIS", "SUGGESTION_REPORT"})
    @DisplayName("AC-71 配额达 100%：非核心任务被暂停且显式提示（INV-10）")
    void ac71_quotaExhausted_blocksNonCoreTask(AiTaskKind taskKind) {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.get(USED_KEY)).thenReturn("1000");

        assertThatThrownBy(() -> quotaGuard.checkAllowed(taskKind, MODEL_ID))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.TOO_MANY_REQUESTS);
                    assertThat(ex.getMessage()).contains("配额").contains("非核心任务");
                });
    }

    @Test
    @DisplayName("AC-71 配额达 100%：核心任务（导入校验等人工交互链路）不受影响")
    void ac71_quotaExhausted_coreTaskUnaffected() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.get(USED_KEY)).thenReturn("1200");

        quotaGuard.checkAllowed(AiTaskKind.CORE, MODEL_ID);
    }

    @Test
    @DisplayName("INV-10 配额未用尽：非核心任务允许调用")
    void inv10_belowQuota_allowsNonCoreTask() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.get(USED_KEY)).thenReturn("999");

        quotaGuard.checkAllowed(AiTaskKind.SKILL_TAGGING, MODEL_ID);
    }

    @Test
    @DisplayName("REQ-69 未配置配额：不拦截非核心任务（不静默当作已耗尽）")
    void req69_quotaMissing_allowsNonCoreTask() {
        when(modelQuotaMapper.selectOne(any())).thenReturn(null);

        quotaGuard.checkAllowed(AiTaskKind.SKILL_TAGGING, MODEL_ID);
    }

    @Test
    @DisplayName("AC-71 达预警阈值 80%：经站内通知提醒管理员且每月仅提醒一次")
    void ac71_warningThreshold_notifiesOncePerMonth() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.setIfAbsent(WARN_KEY, "1")).thenReturn(true, false);
        when(valueOps.increment(USED_KEY, 300L)).thenReturn(850L, 900L);

        quotaGuard.recordUsage(MODEL_ID, 300L);
        quotaGuard.recordUsage(MODEL_ID, 50L);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), anyString(), payload.capture());
        assertThat(payload.getValue()).contains("模型配额预警").contains("IN_APP").contains("850");
    }

    @Test
    @DisplayName("AC-71 用量恰好达到预警阈值（80%）：触发一次站内提醒")
    void ac71_warningThresholdExactBoundary_notifies() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.setIfAbsent(WARN_KEY, "1")).thenReturn(true);
        when(valueOps.increment(USED_KEY, 300L)).thenReturn(800L);

        quotaGuard.recordUsage(MODEL_ID, 300L);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), anyString(), payload.capture());
        assertThat(payload.getValue()).contains("模型配额预警").contains("800");
    }

    @Test
    @DisplayName("REQ-69 未达预警阈值：不产生提醒")
    void req69_belowThreshold_noWarning() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.increment(USED_KEY, 100L)).thenReturn(500L);

        quotaGuard.recordUsage(MODEL_ID, 100L);

        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
        verify(valueOps, never()).setIfAbsent(eq(WARN_KEY), anyString());
    }

    @Test
    @DisplayName("REQ-69 每次实际调用后精确同步当月已用量到 model_quota.used_tokens")
    void req69_recordUsage_persistsUsedTokens() {
        stubQuota(1000L, "80.00", "IN_APP");
        when(valueOps.increment(USED_KEY, 120L)).thenReturn(120L);

        quotaGuard.recordUsage(MODEL_ID, 120L);

        ArgumentCaptor<ModelQuota> captor = ArgumentCaptor.forClass(ModelQuota.class);
        verify(modelQuotaMapper).updateById(captor.capture());
        assertThat(captor.getValue().getUsedTokens()).isEqualTo(120L);
    }

    @Test
    @DisplayName("REQ-69 保存配额配置：按月写入配额/预警阈值/通知方式")
    void req69_updateQuota_persistsCurrentMonth() {
        when(modelConfigMapper.selectById(MODEL_ID)).thenReturn(new ModelConfig());
        when(modelQuotaMapper.selectOne(any())).thenReturn(null);

        QuotaVO vo = quotaGuard.updateQuota(MODEL_ID,
                new QuotaCommand(2_000_000L, new BigDecimal("85"), "IN_APP"));

        ArgumentCaptor<ModelQuota> captor = ArgumentCaptor.forClass(ModelQuota.class);
        verify(modelQuotaMapper).insert(captor.capture());
        ModelQuota saved = captor.getValue();
        assertThat(saved.getModelId()).isEqualTo(MODEL_ID);
        assertThat(saved.getQuotaMonth()).isEqualTo(MONTH);
        assertThat(saved.getMonthlyTokenQuota()).isEqualTo(2_000_000L);
        assertThat(saved.getAlertThresholdPct()).isEqualByComparingTo("85");
        assertThat(saved.getNotifyMethod()).isEqualTo("IN_APP");
        assertThat(vo.quotaMonth()).isEqualTo(MONTH);
    }

    @Test
    @DisplayName("REQ-69 保存配额配置：已有记录时更新本周期的配额与阈值")
    void req69_updateQuota_updatesExistingRow() {
        when(modelConfigMapper.selectById(MODEL_ID)).thenReturn(new ModelConfig());
        ModelQuota existing = new ModelQuota();
        existing.setModelId(MODEL_ID);
        existing.setQuotaMonth(MONTH);
        existing.setUsedTokens(10L);
        when(modelQuotaMapper.selectOne(any())).thenReturn(existing);

        quotaGuard.updateQuota(MODEL_ID,
                new QuotaCommand(500L, new BigDecimal("70"), "IN_APP"));

        ArgumentCaptor<ModelQuota> captor = ArgumentCaptor.forClass(ModelQuota.class);
        verify(modelQuotaMapper).updateById(captor.capture());
        assertThat(captor.getValue().getMonthlyTokenQuota()).isEqualTo(500L);
        assertThat(captor.getValue().getAlertThresholdPct()).isEqualByComparingTo("70");
        assertThat(captor.getValue().getNotifyMethod()).isEqualTo("IN_APP");
        verify(modelQuotaMapper, never()).insert(any(ModelQuota.class));
    }

    @ParameterizedTest(name = "非法配额配置：{0}")
    @MethodSource("invalidQuotaCommands")
    @DisplayName("REQ-69 配额配置校验：配额/阈值/通知方式非法显式 400")
    void req69_updateQuotaRejectsInvalid(String reason, QuotaCommand command) {
        when(modelConfigMapper.selectById(MODEL_ID)).thenReturn(new ModelConfig());

        assertThatThrownBy(() -> quotaGuard.updateQuota(MODEL_ID, command))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(modelQuotaMapper, never()).insert(any(ModelQuota.class));
        verify(modelQuotaMapper, never()).updateById(any(ModelQuota.class));
    }

    @Test
    @DisplayName("REQ-69 配额配置引用不存在的模型：显式 404")
    void req69_updateQuotaUnknownModel_notFound() {
        when(modelConfigMapper.selectById(MODEL_ID)).thenReturn(null);

        assertThatThrownBy(() -> quotaGuard.updateQuota(MODEL_ID,
                new QuotaCommand(100L, new BigDecimal("80"), "IN_APP")))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private static Stream<Arguments> invalidQuotaCommands() {
        return Stream.of(
                Arguments.of("配置为空", (QuotaCommand) null),
                Arguments.of("配额为空", new QuotaCommand(null, new BigDecimal("80"), "IN_APP")),
                Arguments.of("配额为 0", new QuotaCommand(0L, new BigDecimal("80"), "IN_APP")),
                Arguments.of("阈值为负", new QuotaCommand(100L, new BigDecimal("-1"), "IN_APP")),
                Arguments.of("阈值超界", new QuotaCommand(100L, new BigDecimal("101"), "IN_APP")),
                Arguments.of("邮件本期不实现", new QuotaCommand(100L, new BigDecimal("80"), "EMAIL")),
                Arguments.of("通知方式非法", new QuotaCommand(100L, new BigDecimal("80"), "SMS")));
    }

    private void stubQuota(long monthlyQuota, String threshold, String notifyMethod) {
        ModelQuota quota = new ModelQuota();
        quota.setModelId(MODEL_ID);
        quota.setQuotaMonth(MONTH);
        quota.setMonthlyTokenQuota(monthlyQuota);
        quota.setUsedTokens(0L);
        quota.setAlertThresholdPct(new BigDecimal(threshold));
        quota.setNotifyMethod(notifyMethod);
        when(modelQuotaMapper.selectOne(any())).thenReturn(quota);
    }
}
