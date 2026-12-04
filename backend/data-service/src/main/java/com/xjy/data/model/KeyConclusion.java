package com.xjy.data.model;

/**
 * 年度关键结论（achievement_ledger item_kind=CONCLUSION）：含支撑指标与"查看分析依据"跳转。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2。
 */
public record KeyConclusion(String conclusion, String supportMetric, String jumpRef) {
}
