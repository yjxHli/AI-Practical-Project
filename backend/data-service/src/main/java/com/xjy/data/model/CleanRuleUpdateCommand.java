package com.xjy.data.model;

/**
 * 清洗规则启停与参数维护命令：ruleCode 为内置规则编码，params 为 JSON 文本（可空）。
 * Implements: spec.md#REQ-76、AC-94；plan.md#3.2 /api/v1/quality/rules。
 */
public record CleanRuleUpdateCommand(String ruleCode, Boolean enabled, String params) {
}
