package com.xjy.ai.model;

/**
 * 技能标签 AI 自动映射结果：standardTagId 为空表示模型无法判定或置信度不足，保留人工兜底。
 * confidence 为 0~1 的置信度。Implements: spec.md#REQ-08、AC-10。
 */
public record SkillTagMappingVO(String tagName, Long standardTagId, Double confidence,
                                String reason) {
}
