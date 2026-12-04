package com.xjy.curriculum.model;

import java.util.List;

/**
 * 知识技能点视图（含布鲁姆层级标签与关联技能标签明细）。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 SkillPointVO。
 */
public record SkillPointVO(
    Long id,
    Long courseId,
    String skillPointCode,
    String moduleName,
    String pointName,
    String abilityGoal,
    String bloomLevel,
    String bloomLabel,
    List<Long> tagSyncIds,
    List<TagRef> tags) {

    /** 关联技能标签明细（用于知识点表格直接展示标签名）。 */
    public record TagRef(Long id, String tagName, String tagType) {
    }
}
