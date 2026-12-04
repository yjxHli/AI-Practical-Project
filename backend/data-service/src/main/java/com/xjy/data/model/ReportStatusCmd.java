package com.xjy.data.model;

/**
 * 报告状态流转命令。
 * Implements: spec.md#REQ-58、AC-60；plan.md#3.2 `PUT /api/v1/reports/{id}/status`。
 */
public record ReportStatusCmd(String status) {
}
