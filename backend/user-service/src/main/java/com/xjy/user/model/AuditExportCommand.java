package com.xjy.user.model;

/**
 * 审计报表导出参数：type=OPERATION/LOGIN（缺省 OPERATION）；range=最近 N 天（1~90，缺省 90）。
 * Implements: plan.md#3.2 /api/v1/audit/reports/export（{type, range}）；spec.md#REQ-25。
 */
public record AuditExportCommand(String type, Integer range) {
}
