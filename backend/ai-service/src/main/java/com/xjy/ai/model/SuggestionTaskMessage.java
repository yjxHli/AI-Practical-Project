package com.xjy.ai.model;

import java.util.List;

/**
 * 建议生成任务消息（suggestion-task 消费契约，与 data-service SuggestionTaskMessage 一致）。
 * Implements: spec.md#REQ-19、REQ-20；plan.md#4.4 suggestion-task。
 */
public record SuggestionTaskMessage(String taskId, String academicYear, String versionNo,
                                    String periodType, String periodValue, List<String> scopes,
                                    String remark, long sampleSize) {
}
