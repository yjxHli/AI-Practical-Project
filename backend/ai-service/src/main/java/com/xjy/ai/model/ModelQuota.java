package com.xjy.ai.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;

/**
 * 模型用量配额实体（model_quota）。
 * Implements: db-design.md#TABLE-10；spec.md#REQ-69、AC-71。
 */
@TableName("model_quota")
public class ModelQuota {

    @TableId(value = "id", type = IdType.AUTO)
    private Long quotaId;
    private Long modelId;
    private String quotaMonth;
    private Long monthlyTokenQuota;
    private Long usedTokens;
    private BigDecimal alertThresholdPct;
    private String notifyMethod;

    public Long getQuotaId() {
        return quotaId;
    }

    public void setQuotaId(Long quotaId) {
        this.quotaId = quotaId;
    }

    public Long getModelId() {
        return modelId;
    }

    public void setModelId(Long modelId) {
        this.modelId = modelId;
    }

    public String getQuotaMonth() {
        return quotaMonth;
    }

    public void setQuotaMonth(String quotaMonth) {
        this.quotaMonth = quotaMonth;
    }

    public Long getMonthlyTokenQuota() {
        return monthlyTokenQuota;
    }

    public void setMonthlyTokenQuota(Long monthlyTokenQuota) {
        this.monthlyTokenQuota = monthlyTokenQuota;
    }

    public Long getUsedTokens() {
        return usedTokens;
    }

    public void setUsedTokens(Long usedTokens) {
        this.usedTokens = usedTokens;
    }

    public BigDecimal getAlertThresholdPct() {
        return alertThresholdPct;
    }

    public void setAlertThresholdPct(BigDecimal alertThresholdPct) {
        this.alertThresholdPct = alertThresholdPct;
    }

    public String getNotifyMethod() {
        return notifyMethod;
    }

    public void setNotifyMethod(String notifyMethod) {
        this.notifyMethod = notifyMethod;
    }
}
