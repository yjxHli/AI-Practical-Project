package com.xjy.data.model;

/**
 * 建议清单统计（类型分布）。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 SuggestionListVO。
 */
public record SuggestionTypeCount(String suggestionType, long total) {
}
