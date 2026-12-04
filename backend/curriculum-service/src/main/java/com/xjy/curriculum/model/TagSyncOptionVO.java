package com.xjy.curriculum.model;

/**
 * 课程侧已同步技能标签候选（技能点关联选择用）。
 * Implements: spec.md#REQ-18、REQ-53；plan.md#3.2 `/course-updates/tags`。
 */
public record TagSyncOptionVO(Long id, String sourceTagRef, String tagName, String tagType) {
}
