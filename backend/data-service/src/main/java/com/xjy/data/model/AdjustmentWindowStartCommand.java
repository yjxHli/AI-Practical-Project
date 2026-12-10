package com.xjy.data.model;

/**
 * 发起新的调整建议评审：评审主题与可选起止日期。
 * 未提供日期时继承最近窗口的起止日期。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/api/v1/suggestions/adjustment-window/start`。
 */
public record AdjustmentWindowStartCommand(String windowName, String startDate, String endDate) {
}
