package com.xjy.ai.model;

/**
 * 模型启停/灰度流量验证动作：ENABLE 启用、DISABLE 停用。
 * Implements: plan.md#3.2 /api/v1/admin/models/{id}/status。
 */
public record ModelStatusCommand(String action) {
}
