package com.xjy.curriculum.model;

/**
 * 课程更新提示转建议命令（curriculum-service → data-service 内部接口）。
 * 由课程侧按 update_hint 已存提示组装；highPriority 决定建议优先级高/中。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/suggestions/from-course-update`（v3.42.0）。
 */
public record CourseUpdateSuggestionCommand(String stdTagRef, String skillName, Double growthRate,
                                            String courseCoverage, String suggestionText,
                                            boolean highPriority) {
}
