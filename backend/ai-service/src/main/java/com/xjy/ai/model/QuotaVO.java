package com.xjy.ai.model;

import java.math.BigDecimal;

/**
 * 模型配额回显：本周期配额、已用量、预警阈值与通知方式。
 * Implements: plan.md#3.2 /api/v1/admin/models/{id}/quota QuotaVO；spec.md#REQ-69、AC-71。
 */
public record QuotaVO(Long modelId, String quotaMonth, Long monthlyTokenQuota, Long usedTokens,
                      BigDecimal alertThresholdPct, String notifyMethod) {
}
