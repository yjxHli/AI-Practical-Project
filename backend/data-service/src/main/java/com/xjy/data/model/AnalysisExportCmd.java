package com.xjy.data.model;

/**
 * 分析导出命令：导出类型（ANALYSIS_SET/JOB_DETAILS/SKILL_LIST）+ 分析筛选条件。
 * Implements: spec.md#REQ-45、AC-46；plan.md#3.2 `/api/v1/analysis/exports`（v3.39.0）。
 */
public record AnalysisExportCmd(String type, String periodType, String periodValue,
                                String region, String industry, String jobFamily) {
}
