package com.xjy.data.model;

/**
 * 专业调整建议报告导出请求：reportId 暂无数据模型关联（TABLE-24 无关联字段），暂不支持。
 * Implements: spec.md#REQ-73、AC-91；plan.md#3.2 `/api/v1/suggestions/export`。
 */
public record SuggestionExportCmd(Long reportId, String type, String status, String format) {
}
