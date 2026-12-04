package com.xjy.data.model;

/**
 * 采纳同义词合并建议命令：指定保留标签（须属于建议的同义词组）。
 * Implements: spec.md#REQ-07；plan.md#3.2 POST /api/v1/skill-tags/pending-items/{id}/accept。
 */
public record PendingAcceptCommand(Long keepTagId) {
}
