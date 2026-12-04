package com.xjy.data.model;

/**
 * 导入结果面板：顶部四统计标签 + 岗位分页列表 + 右侧四质量指标（口径=本次导入批次，ASM-09）。
 * Implements: plan.md#3.2 ImportResultVO；spec.md#AC-80、INV-09。
 */
public record ImportResultVO(long totalRecords, long validRecords, long duplicateRecords,
                             long missingFieldRecords, PageVO<JobBriefVO> jobPage,
                             ImportQualityVO quality) {
}
