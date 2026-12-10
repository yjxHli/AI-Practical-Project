package com.xjy.ai.model;

/**
 * 年度关键结论生成请求：年度与已汇总的统计/成果/岗位/技能摘要。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/internal/ai/annual-conclusions`。
 */
public record AnnualConclusionRequest(int year, String dataSummary) {
}
