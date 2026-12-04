package com.xjy.data.model;

import java.util.List;

/**
 * 课程技能点快照（curriculum-service `/internal/course/skill-points` 响应）：
 * 技能点所属课程/模块、名称与关联技能标签，用于导入自动分析判断岗位技能覆盖。
 * Implements: spec.md#REQ-06、REQ-18；plan.md#3.2 `/internal/course/skill-points`。
 */
public record CourseSkillPointSnapshotVO(
        Long skillPointId,
        Long courseId,
        String courseName,
        String moduleName,
        String pointName,
        List<String> tags) {
}
