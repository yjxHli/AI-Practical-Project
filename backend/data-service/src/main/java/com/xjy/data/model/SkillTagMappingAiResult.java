package com.xjy.data.model;

/**
 * 技能标签 AI 自动映射结果：standardTagId 为空或置信度不足时保留 UNMAPPED 转人工兜底。
 * confidence 为 0~1。Implements: spec.md#REQ-08、AC-10。
 */
public record SkillTagMappingAiResult(String tagName, Long standardTagId, Double confidence,
                                      String reason) {
}
