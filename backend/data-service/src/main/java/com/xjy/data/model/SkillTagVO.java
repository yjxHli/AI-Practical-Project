package com.xjy.data.model;

/**
 * 标准技能标签列表项：编码/名称/分类/关联岗位数/热度指数/同比/状态，热度指数与看板技能热度同口径。
 * Implements: spec.md#REQ-07、AC-08、ASM-10；plan.md#3.2 /api/v1/skill-tags。
 */
public record SkillTagVO(Long id, String tagCode, String tagName, String tagType, String category,
                         long relatedJobCount, double heatIndex, Double yoy, String status) {
}
