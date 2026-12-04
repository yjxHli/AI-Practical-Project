package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * ai-service 需求预测响应（内部接口返回结构，趋势方向为中文）。
 * Implements: plan.md#3.2 /internal/ai/predict-demand；spec.md#REQ-72、AC-98。
 */
public record AiPredictionResponse(String horizon, double predictedValue, String trendDirection,
                                   String growthHint, double backtestMape,
                                   boolean mapeWithinThreshold, String mapeNote,
                                   String modelVersion, LocalDateTime generatedAt) {
}
