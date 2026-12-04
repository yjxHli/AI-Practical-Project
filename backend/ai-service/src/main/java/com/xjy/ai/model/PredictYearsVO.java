package com.xjy.ai.model;

/**
 * 趋势预测年份推断响应：下一周期（12 个月）预测合计值；available=false 表示该年份不可用。
 * 失败由服务显式抛错（UH-13），不返回伪造值。
 * Implements: plan.md#3.2 `/internal/ai/predict-years`；spec.md#REQ-29、AC-35。
 */
public record PredictYearsVO(Double value, boolean available, String note) {
}
