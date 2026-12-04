package com.xjy.data.model;

/**
 * 导入结果四质量指标：必填字段完整率、重复职位识别数量、异常薪资范围数量、技能标签归一化完整度（未完成打标时为"标注进行中"）。
 * Implements: plan.md#3.2 ImportResultVO.quality；spec.md#AC-80、INV-09。
 */
public record ImportQualityVO(Double requiredFieldCompleteRate, long duplicateJobCount,
                              long abnormalSalaryCount, Object tagNormalizationRate) {
}
