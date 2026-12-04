package com.xjy.data.model;

/**
 * 标签映射校正命令：tagId 为待校正的原始/抽取标签（job_tag），standardTagId 为校正后的标准技能标签。
 * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 POST /api/v1/skill-tags/mappings/correct。
 */
public record TagMappingCommand(Long tagId, Long standardTagId) {
}
