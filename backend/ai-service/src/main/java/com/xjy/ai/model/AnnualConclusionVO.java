package com.xjy.ai.model;

/**
 * 年度关键结论：结论、支撑指标与“查看分析依据”跳转引用。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/internal/ai/annual-conclusions`。
 */
public record AnnualConclusionVO(String conclusion, String supportMetric, String jumpRef) {
}
