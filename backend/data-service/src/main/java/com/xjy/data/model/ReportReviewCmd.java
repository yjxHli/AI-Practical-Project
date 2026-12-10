package com.xjy.data.model;

/**
 * 报告评审操作命令：动作（APPROVE/REJECT）与评审意见（驳回必填）。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review`。
 */
public record ReportReviewCmd(String action, String opinion) {
}
