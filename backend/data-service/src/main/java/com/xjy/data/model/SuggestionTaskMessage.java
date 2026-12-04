package com.xjy.data.model;

import java.util.List;

/**
 * 建议生成任务消息（suggestion-task）：任务编码为业务键，随附生成参数与样本量。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25；plan.md#4.4 suggestion-task。
 */
public record SuggestionTaskMessage(String taskId, String academicYear, String versionNo,
                                    String periodType, String periodValue, List<String> scopes,
                                    String remark, long sampleSize) {
}
