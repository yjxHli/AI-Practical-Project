package com.xjy.data.model;

import java.util.List;

/**
 * 技能标签 AI 自动映射请求：待映射标签（含类型与原文）+ 受控数量的标准标签候选。
 * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
 */
public record SkillTagMappingAiRequest(List<TagItem> tags, List<StandardTagItem> candidates) {

    /** 待映射标签：rawText 保留原文，供模型判断语义。 */
    public record TagItem(String tagName, String tagType, String rawText) {
    }

    /** 标准标签候选：standardTagId 只能在此范围内取值。 */
    public record StandardTagItem(Long id, String tagName, String tagCode, String tagType) {
    }
}
