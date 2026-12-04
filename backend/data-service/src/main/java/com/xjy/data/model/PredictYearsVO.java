package com.xjy.data.model;

/**
 * 趋势预测年份推断响应：下一周期预测合计值；available=false 表示推断失败（该年份不可用）。
 * Implements: plan.md#3.2 `/internal/ai/predict-years`；spec.md#REQ-29、AC-35、UH-13。
 */
public record PredictYearsVO(Double value, boolean available, String note) {
}
