package com.xjy.data.model;

/**
 * 年度关键结论生成请求（data-service → ai-service）：年度与已汇总的统计摘要。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/internal/ai/annual-conclusions`。
 */
public record AnnualConclusionAiRequest(int year, String dataSummary) {
}
