package com.xjy.data.model;

/**
 * 年度关键结论生成结果（ai-service → data-service）：结论、支撑指标与跳转引用。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/internal/ai/annual-conclusions`。
 */
public record AnnualConclusionAiResult(String conclusion, String supportMetric, String jumpRef) {
}
