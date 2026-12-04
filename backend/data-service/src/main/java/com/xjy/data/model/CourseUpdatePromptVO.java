package com.xjy.data.model;

/**
 * 课程更新提示只读快照（curriculum `/internal/course/update-prompts` 契约）。
 * 读取 update_hint 持久化结果，courseCoverage 为六种更新提示状态之一。
 * Implements: spec.md#REQ-42、AC-43、REQ-54；plan.md#3.2 `/internal/course/update-prompts`（v3.36.0）。
 */
public record CourseUpdatePromptVO(
    String stdTagRef,
    String skillName,
    Double growthRate,
    String courseCoverage,
    String suggestionText,
    boolean pendingUpdate,
    boolean highPriority) {
}
