package com.xjy.ai.model;

import java.time.LocalDateTime;

/**
 * 需求预测结果：预测值/趋势方向/增长提示/回测 MAPE（超阈值显式未达标）/模型版本/生成时间。
 * 数据不足时由服务显式抛错，不返回伪造预测值。
 * Implements: spec.md#REQ-72、AC-98；plan.md#3.2 /internal/ai/predict-demand。
 */
public record PredictionVO(String horizon, double predictedValue, String trendDirection,
                           String growthHint, double backtestMape, boolean mapeWithinThreshold,
                           String mapeNote, String modelVersion, LocalDateTime generatedAt) {
}
