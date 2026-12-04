package com.xjy.ai.model;

import java.math.BigDecimal;

/**
 * 模型配额配置命令：月度 token 配额/预警阈值/通知方式。
 * Implements: plan.md#3.2 /api/v1/admin/models/{id}/quota QuotaCmd；spec.md#REQ-69。
 */
public record QuotaCommand(Long monthlyTokenQuota, BigDecimal alertThresholdPct, String notifyMethod) {
}
