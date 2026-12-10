package com.xjy.ai.model;

import java.util.List;

/**
 * 技能标签 AI 自动映射请求：待映射原始标签（保留 tagType 与原文）+ 受控数量的标准标签候选。
 * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
 */
public record SkillTagMappingRequest(List<SkillTagItem> tags, List<StandardTagItem> candidates) {

    /** 待映射原始标签：tagName 为标签名，rawText 为原文（与 tagName 同源，保留语义上下文）。 */
    public record SkillTagItem(String tagName, String tagType, String rawText) {
    }

    /** 标准标签候选：仅允许在这些 id 中给出映射。 */
    public record StandardTagItem(Long id, String tagName, String tagCode, String tagType) {
    }
}
