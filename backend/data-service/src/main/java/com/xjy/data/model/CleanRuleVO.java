package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 清洗规则视图：规则编码/名称/启停/参数与最近变更留痕（AC-94）。
 * Implements: spec.md#REQ-76、AC-94；db-design.md#TABLE-43。
 */
public record CleanRuleVO(String ruleCode, String ruleName, boolean enabled, String params,
                          String updatedBy, LocalDateTime updatedAt) {
}
