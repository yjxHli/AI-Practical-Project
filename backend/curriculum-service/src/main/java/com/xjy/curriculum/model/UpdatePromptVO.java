package com.xjy.curriculum.model;

/**
 * 课程更新提示视图（TABLE-40 update_hint）。
 * courseCoverage 为六种更新提示状态之一；pendingUpdate/highPriority 对应待更新与高优先级标记（ASM-16）。
 * Implements: spec.md#REQ-54、AC-54、ASM-16；plan.md#3.2 `/course-updates/prompts`。
 */
public record UpdatePromptVO(String stdTagRef, String skillName, Double growthRate,
                             String courseCoverage, String suggestionText,
                             boolean pendingUpdate, boolean highPriority) {
}
