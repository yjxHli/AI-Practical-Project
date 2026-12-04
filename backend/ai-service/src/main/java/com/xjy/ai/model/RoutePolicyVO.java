package com.xjy.ai.model;

/**
 * 模型路由策略回显：主备模型、触发条件、启停与当前生效模型。
 * Implements: plan.md#3.2 /api/v1/admin/models/route-policy；spec.md#REQ-68、AC-70。
 */
public record RoutePolicyVO(Long primaryModelId, Long backupModelId, Integer consecutiveFailures,
                            Long timeoutMillis, Integer errorRatePct, boolean enabled,
                            Long activeModelId) {
}
