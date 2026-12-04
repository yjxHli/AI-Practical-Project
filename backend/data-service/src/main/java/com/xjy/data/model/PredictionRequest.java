package com.xjy.data.model;

import java.util.List;
import java.util.Map;

/**
 * 预测请求（data-service → ai-service 内部接口）：历史月度有效职位序列 + 周期 + 筛选条件。
 * Implements: plan.md#3.2 /internal/ai/predict-demand；spec.md#REQ-72、AC-98。
 */
public record PredictionRequest(List<Double> series, String horizon, Map<String, String> filters) {
}
