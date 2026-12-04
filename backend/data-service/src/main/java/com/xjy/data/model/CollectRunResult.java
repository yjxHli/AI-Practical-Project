package com.xjy.data.model;

/**
 * 手动触发采集结果：本次执行生成的导入任务编号（停用任务跳过时为 null）。
 * Implements: spec.md#REQ-75、AC-93；plan.md#3.2 /api/v1/collect-tasks/{id}/run。
 */
public record CollectRunResult(Long runId) {
}
