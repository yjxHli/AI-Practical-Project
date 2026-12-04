package com.xjy.ai.model;

import java.util.List;
import java.util.Map;

/**
 * 需求预测请求：历史月度岗位需求（有效职位口径）+ 周期（QUARTER/YEAR）+ 筛选条件（区域/行业/岗位族）。
 * Implements: spec.md#REQ-72、AC-98；plan.md#3.2 /internal/ai/predict-demand。
 */
public record PredictionRequest(List<Double> series, String horizon, Map<String, String> filters) {
}
