package com.xjy.data.model;

/**
 * 年度关键结论生成命令：年度缺省为当前年。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-conclusions/generate`。
 */
public record AnnualConclusionGenerateCommand(Integer year) {
}
