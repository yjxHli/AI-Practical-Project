package com.xjy.data.model;

/**
 * 字段映射规则（映射视图 rules 项）：来源=缓存/AI/人工，含置信度与待确认标记。
 * Implements: spec.md#REQ-04、AC-77、AC-78；plan.md#3.2 MappingViewVO。
 */
public record MappingRuleVO(String sourceCol, String targetField, Integer confidence,
                            String source, String suggestion, boolean needConfirm) {
}
