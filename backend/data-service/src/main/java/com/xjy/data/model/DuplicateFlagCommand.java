package com.xjy.data.model;

/**
 * 重复标记维护命令：true=重新标记重复，false=取消重复标记（取消后重新进入统计，AC-59）。
 * Implements: spec.md#REQ-57、AC-59、INV-01；plan.md#3.2 /api/v1/data/records/{id}/duplicate-flag。
 */
public record DuplicateFlagCommand(Boolean duplicate) {
}
