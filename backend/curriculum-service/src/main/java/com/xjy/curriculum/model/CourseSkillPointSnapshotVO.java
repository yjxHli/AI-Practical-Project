package com.xjy.curriculum.model;

import java.util.List;

/**
 * 课程技能点快照：技能点所属课程/模块、名称与关联技能标签名称，
 * 供 data-service 在导入自动分析时判断岗位是否覆盖已有技能点。
 * Implements: plan.md#3.2 `/internal/course/skill-points`；spec.md#REQ-06、REQ-18。
 */
public record CourseSkillPointSnapshotVO(
    Long skillPointId,
    Long courseId,
    String courseName,
    String moduleName,
    String pointName,
    List<String> tags) {
}
