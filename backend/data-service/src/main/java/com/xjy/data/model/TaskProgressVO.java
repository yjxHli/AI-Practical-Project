package com.xjy.data.model;

/**
 * 建议生成任务进度（NFR-04：完成/失败显式，前端轮询）。
 * Implements: spec.md#REQ-19、NFR-04；plan.md#3.2 `/api/v1/suggestions/tasks/{taskId}`。
 */
public record TaskProgressVO(String taskId, String status, int progressPercent, String message,
                             String createdAt) {
}
