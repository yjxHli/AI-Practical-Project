package com.xjy.curriculum.model;

/**
 * 课程技能点关联标签查询行（TABLE-33 course、TABLE-34 skill_point、TABLE-37 skill_point_tag_link、
 * TABLE-35 tag_sync）；一个技能点关联多个标签时返回多行，由服务层聚合成快照。
 * Implements: plan.md#3.2 `/internal/course/skill-points`。
 */
public record CourseSkillPointTagRow(
    Long skillPointId,
    Long courseId,
    String courseName,
    String moduleName,
    String pointName,
    String tagName) {
}
