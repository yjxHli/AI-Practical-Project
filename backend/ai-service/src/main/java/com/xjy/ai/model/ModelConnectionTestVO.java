package com.xjy.ai.model;

/**
 * 模型连通性测试结果：成功/失败均显式返回，附带耗时与诊断信息。
 * Implements: spec.md#REQ-67；plan.md#3.2 /api/v1/admin/models/{id}/test-connection。
 */
public record ModelConnectionTestVO(Long modelId, boolean success, long latencyMs, String message) {
}
