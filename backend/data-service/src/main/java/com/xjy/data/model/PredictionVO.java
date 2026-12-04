package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 需求预测结果视图：预测值/趋势方向/增长提示/MAPE/模型版本/生成时间 + 目标周期。
 * Implements: spec.md#REQ-72、AC-98；plan.md#3.2 /analysis/prediction；db-design.md#TABLE-46。
 */
public record PredictionVO(String periodType, String targetPeriod, double predictedValue,
                           String trendDirection, String growthHint, double mape,
                           boolean mapeWithinThreshold, String mapeNote, String modelVersion,
                           LocalDateTime generatedAt) {
}
