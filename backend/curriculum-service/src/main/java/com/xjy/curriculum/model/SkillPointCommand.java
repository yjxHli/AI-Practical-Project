package com.xjy.curriculum.model;

import java.util.List;

/**
 * 知识技能点新建/维护命令。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 SkillPointCmd。
 */
public record SkillPointCommand(
    String skillPointCode,
    String moduleName,
    String pointName,
    String abilityGoal,
    String bloomLevel,
    List<Long> tagSyncIds) {
}
