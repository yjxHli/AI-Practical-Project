package com.xjy.data.model;

import java.util.List;

/**
 * 趋势预测年份推断请求（data-service → ai-service）：历史月度有效职位序列。
 * Implements: plan.md#3.2 `/internal/ai/predict-years`；spec.md#REQ-29、AC-35。
 */
public record PredictYearsRequest(List<Double> series) {
}
