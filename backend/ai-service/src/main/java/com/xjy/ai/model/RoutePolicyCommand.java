package com.xjy.ai.model;

/**
 * 模型路由策略命令：主模型/备用模型、触发条件（连续失败 N 次/超时/错误率）、策略启停。
 * Implements: plan.md#3.2 /api/v1/admin/models/route-policy；spec.md#REQ-68。
 */
public record RoutePolicyCommand(Long primaryModelId, Long backupModelId, Integer consecutiveFailures,
                                 Long timeoutMillis, Integer errorRatePct, Boolean enabled) {
}
