package com.xjy.data.model;

/**
 * 目标企业清单导入结果：本次写入条数与全量替换后清单总数。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2。
 */
public record TargetCompanyImportResultVO(int imported, long total) {
}
