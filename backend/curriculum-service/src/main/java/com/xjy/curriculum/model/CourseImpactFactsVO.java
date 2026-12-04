package com.xjy.curriculum.model;

/**
 * 调整影响评估所需课程侧事实（内部接口契约）：体系标识、课程总数、技能点对齐/资源完备课程数、附件总数。
 * Implements: spec.md#REQ-50、AC-50（方案 B）；plan.md#3.2 `/internal/course/impact-facts`。
 */
public record CourseImpactFactsVO(long courseSystemId, String academicYear, String versionNo,
                                  long courseTotal, long coursesWithSkillPoint,
                                  long attachmentTotal, long coursesWithAttachment) {
}
