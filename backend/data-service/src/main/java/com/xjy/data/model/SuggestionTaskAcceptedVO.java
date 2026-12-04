package com.xjy.data.model;

/**
 * 建议生成任务受理结果（仅返回任务编码，前端据此轮询进度）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/generate`。
 */
public record SuggestionTaskAcceptedVO(String taskId) {
}
