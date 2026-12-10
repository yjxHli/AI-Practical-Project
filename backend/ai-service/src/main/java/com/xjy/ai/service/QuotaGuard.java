package com.xjy.ai.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.ModelQuota;
import com.xjy.ai.model.QuotaCommand;
import com.xjy.ai.model.QuotaVO;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 用量配额守卫：Redis 计数用量；达 100% 暂停非核心任务（显式提示），核心任务不受影响；
 * 达预警阈值经站内通知提醒管理员（每月一次，经 audit-log 汇聚操作日志）；邮件发送本期不实现。
 * Implements: spec.md#REQ-69、AC-71、INV-10、ASM-12；plan.md#1.2 UH-10；
 * plan.md#3.2 /api/v1/admin/models/{id}/quota；db-design.md#TABLE-10 model_quota。
 */
@Service
public class QuotaGuard {

    private static final Logger log = LoggerFactory.getLogger(QuotaGuard.class);
    private static final String USED_KEY_PREFIX = "ai:quota:used:";
    private static final String WARNED_KEY_PREFIX = "ai:quota:warned:";
    private static final String AUDIT_PATH = "/api/v1/admin/models";
    private static final String AUDIT_METHOD = "MODEL_QUOTA";
    private static final Set<String> NOTIFY_METHODS = Set.of("IN_APP");
    private static final BigDecimal DEFAULT_THRESHOLD_PCT = new BigDecimal("80");

    private final ModelQuotaMapper modelQuotaMapper;
    private final ModelConfigMapper modelConfigMapper;
    private final StringRedisTemplate redisTemplate;
    private final MessagePublisher messagePublisher;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public QuotaGuard(ModelQuotaMapper modelQuotaMapper, ModelConfigMapper modelConfigMapper,
                      StringRedisTemplate redisTemplate, MessagePublisher messagePublisher,
                      ObjectMapper objectMapper, Clock clock) {
        this.modelQuotaMapper = modelQuotaMapper;
        this.modelConfigMapper = modelConfigMapper;
        this.redisTemplate = redisTemplate;
        this.messagePublisher = messagePublisher;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    /**
     * 调用前校验：非核心任务在配额用尽时显式拒绝；核心任务（导入校验等人工交互链路）不受影响。
     * Implements: spec.md#INV-10、AC-71。
     */
    public void checkAllowed(AiTaskKind taskKind, long modelId) {
        if (taskKind == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "AI 任务类型不能为空");
        }
        if (!taskKind.isNonCore()) {
            return;
        }
        ModelQuota quota = loadQuota(modelId);
        if (quota == null) {
            return;
        }
        long used = usedTokens(modelId);
        if (used >= quota.getMonthlyTokenQuota()) {
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS,
                    "模型配额已用尽（已用 " + used + "/" + quota.getMonthlyTokenQuota()
                            + " tokens），非核心任务已暂停");
        }
    }

    /** 记录一次实际 token 用量；跨过预警阈值时按配置方式提醒管理员（每月一次）。 */
    public void recordUsage(long modelId, long tokens) {
        if (tokens <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "token 用量必须大于 0");
        }
        String month = currentMonth();
        Long newUsed = redisTemplate.opsForValue().increment(usedKey(month, modelId), tokens);
        if (newUsed == null) {
            throw new IllegalStateException("模型配额 Redis 计数失败：modelId=" + modelId);
        }
        ModelQuota quota = loadQuota(modelId);
        if (quota != null) {
            // 精确记账：每次实际调用后同步当月已用量，避免仅依赖月度 Job 导致页面长期显示 0。
            quota.setUsedTokens(newUsed);
            modelQuotaMapper.updateById(quota);
            warnIfThresholdReached(month, modelId, quota, newUsed);
        }
    }

    public QuotaVO currentQuota(long modelId) {
        ModelQuota quota = loadQuota(modelId);
        if (quota == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型配额未配置：" + modelId);
        }
        return new QuotaVO(modelId, quota.getQuotaMonth(), quota.getMonthlyTokenQuota(),
                usedTokens(modelId), quota.getAlertThresholdPct(), quota.getNotifyMethod());
    }

    /** 当前周期已用 token（月度统计 Job 同步落库用）。 */
    public long currentUsedTokens(long modelId) {
        return usedTokens(modelId);
    }

    /** 按当前用量评估预警阈值：跨阈值时按配置通知方式提醒管理员（每月一次）。 */
    public void evaluateThreshold(long modelId) {
        ModelQuota quota = loadQuota(modelId);
        if (quota == null) {
            return;
        }
        warnIfThresholdReached(currentMonth(), modelId, quota, usedTokens(modelId));
    }

    /** 保存本周期配额配置：模型必须存在；配额/阈值/通知方式非法显式 400。 */
    public QuotaVO updateQuota(long modelId, QuotaCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "配额配置不能为空");
        }
        if (command.monthlyTokenQuota() == null || command.monthlyTokenQuota() <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "月度配额必须大于 0");
        }
        BigDecimal threshold = command.alertThresholdPct() == null
                ? DEFAULT_THRESHOLD_PCT : command.alertThresholdPct();
        if (threshold.compareTo(BigDecimal.ZERO) < 0
                || threshold.compareTo(new BigDecimal("100")) > 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "预警阈值必须在 0~100 之间");
        }
        String notifyMethod = command.notifyMethod() == null
                ? "" : command.notifyMethod().trim().toUpperCase(Locale.ROOT);
        if (!NOTIFY_METHODS.contains(notifyMethod)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "通知方式仅支持 IN_APP（站内通知；邮件发送本期不实现）："
                            + command.notifyMethod());
        }
        if (modelConfigMapper.selectById(modelId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型不存在：" + modelId);
        }

        String month = currentMonth();
        ModelQuota quota = loadQuota(modelId);
        if (quota == null) {
            quota = new ModelQuota();
            quota.setModelId(modelId);
            quota.setQuotaMonth(month);
            quota.setUsedTokens(0L);
            quota.setMonthlyTokenQuota(command.monthlyTokenQuota());
            quota.setAlertThresholdPct(threshold);
            quota.setNotifyMethod(notifyMethod);
            modelQuotaMapper.insert(quota);
        } else {
            quota.setMonthlyTokenQuota(command.monthlyTokenQuota());
            quota.setAlertThresholdPct(threshold);
            quota.setNotifyMethod(notifyMethod);
            modelQuotaMapper.updateById(quota);
        }
        return new QuotaVO(modelId, month, quota.getMonthlyTokenQuota(), usedTokens(modelId),
                threshold, notifyMethod);
    }

    private ModelQuota loadQuota(long modelId) {
        return modelQuotaMapper.selectOne(Wrappers.<ModelQuota>lambdaQuery()
                .eq(ModelQuota::getModelId, modelId)
                .eq(ModelQuota::getQuotaMonth, currentMonth()));
    }

    private long usedTokens(long modelId) {
        String value = redisTemplate.opsForValue().get(usedKey(currentMonth(), modelId));
        if (value == null || value.isBlank()) {
            return 0;
        }
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException ex) {
            throw new IllegalStateException("模型配额 Redis 计数非法：" + value, ex);
        }
    }

    private void warnIfThresholdReached(String month, long modelId, ModelQuota quota, long newUsed) {
        BigDecimal usagePct = BigDecimal.valueOf(newUsed).multiply(new BigDecimal("100"))
                .divide(BigDecimal.valueOf(quota.getMonthlyTokenQuota()), 2, RoundingMode.HALF_UP);
        if (usagePct.compareTo(quota.getAlertThresholdPct()) < 0) {
            return;
        }
        String warnedKey = WARNED_KEY_PREFIX + month + ":" + modelId;
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(warnedKey, "1"))) {
            return;
        }
        String operation = "模型配额预警：模型 " + modelId + " 本月已用 " + newUsed
                + " tokens（" + usagePct.toPlainString() + "%），通知方式=" + quota.getNotifyMethod();
        log.warn(operation);
        publishAudit(operation);
    }

    private void publishAudit(String operation) {
        String businessKey = "MODEL-QUOTA-" + UUID.randomUUID();
        QuotaAuditMessage message = new QuotaAuditMessage(0L, operation, AUDIT_METHOD, AUDIT_PATH,
                businessKey, Instant.now(clock).toString());
        try {
            messagePublisher.publish(MqTopic.AUDIT_LOG, businessKey,
                    objectMapper.writeValueAsString(message));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("模型配额预警审计消息序列化失败", ex);
        } catch (RuntimeException ex) {
            log.error("模型配额预警审计发送失败 operation={}", operation, ex);
        }
    }

    private String currentMonth() {
        return YearMonth.now(clock).toString();
    }

    private static String usedKey(String month, long modelId) {
        return USED_KEY_PREFIX + month + ":" + modelId;
    }

    private record QuotaAuditMessage(long userId, String operation, String method, String path,
                                     String traceId, String occurredAt) {
    }
}
