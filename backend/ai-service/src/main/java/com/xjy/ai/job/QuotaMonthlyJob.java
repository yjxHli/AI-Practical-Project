package com.xjy.ai.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.xxl.job.core.handler.annotation.XxlJob;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelQuota;
import com.xjy.ai.service.QuotaGuard;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.YearMonth;
import java.util.List;

/**
 * 配额月度统计与预警 Job：把 Redis 当月 token 用量同步到 model_quota.used_tokens；
 * 跨月自动沿用上月配额配置生成当月记录（用量从 0 起算）；达预警阈值按通知方式提醒管理员；
 * 达 100% 由 QuotaGuard.checkAllowed 暂停非核心任务并显式提示（INV-10）。
 * Implements: spec.md#REQ-69、AC-71、INV-10；plan.md#4.4 定时任务 ④。
 */
@Component
public class QuotaMonthlyJob {

    private static final Logger log = LoggerFactory.getLogger(QuotaMonthlyJob.class);

    private final ModelConfigMapper modelConfigMapper;
    private final ModelQuotaMapper modelQuotaMapper;
    private final QuotaGuard quotaGuard;
    private final Clock clock;

    public QuotaMonthlyJob(ModelConfigMapper modelConfigMapper, ModelQuotaMapper modelQuotaMapper,
                           QuotaGuard quotaGuard, Clock clock) {
        this.modelConfigMapper = modelConfigMapper;
        this.modelQuotaMapper = modelQuotaMapper;
        this.quotaGuard = quotaGuard;
        this.clock = clock;
    }

    @XxlJob("quotaMonthlyStatsJob")
    public void quotaMonthlyStatsJob() {
        run();
    }

    /** 执行一次月度统计：同步用量、补齐当月配额记录、评估预警阈值。 */
    public void run() {
        String month = YearMonth.now(clock).toString();
        List<ModelConfig> models = modelConfigMapper.selectList(null);
        if (models == null) {
            return;
        }
        for (ModelConfig model : models) {
            long modelId = model.getModelId();
            ModelQuota quota = modelQuotaMapper.selectOne(Wrappers.<ModelQuota>lambdaQuery()
                    .eq(ModelQuota::getModelId, modelId)
                    .eq(ModelQuota::getQuotaMonth, month));
            if (quota == null) {
                quota = carryOver(modelId, month);
            }
            long used = quotaGuard.currentUsedTokens(modelId);
            if (quota != null) {
                quota.setUsedTokens(used);
                if (quota.getQuotaId() == null) {
                    modelQuotaMapper.insert(quota);
                } else {
                    modelQuotaMapper.updateById(quota);
                }
            } else {
                log.warn("模型 {} 未配置当期及历史配额，跳过用量同步", modelId);
            }
            quotaGuard.evaluateThreshold(modelId);
        }
    }

    /** 跨月沿用最近一期配额配置，生成当月记录（用量从 0 起算）；无历史配置返回 null。 */
    private ModelQuota carryOver(long modelId, String month) {
        List<ModelQuota> history = modelQuotaMapper.selectList(Wrappers.<ModelQuota>lambdaQuery()
                .eq(ModelQuota::getModelId, modelId)
                .lt(ModelQuota::getQuotaMonth, month)
                .orderByDesc(ModelQuota::getQuotaMonth)
                .last("LIMIT 1"));
        if (history == null || history.isEmpty()) {
            return null;
        }
        ModelQuota previous = history.get(0);
        ModelQuota quota = new ModelQuota();
        quota.setModelId(modelId);
        quota.setQuotaMonth(month);
        quota.setUsedTokens(0L);
        quota.setMonthlyTokenQuota(previous.getMonthlyTokenQuota());
        quota.setAlertThresholdPct(previous.getAlertThresholdPct());
        quota.setNotifyMethod(previous.getNotifyMethod());
        return quota;
    }
}
