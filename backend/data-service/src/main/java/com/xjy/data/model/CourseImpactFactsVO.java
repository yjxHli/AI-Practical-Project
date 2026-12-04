package com.xjy.data.model;

/**
 * 课程侧影响事实（data-service 侧契约副本，与 curriculum-service CourseImpactFactsVO 一致）。
 * Implements: spec.md#REQ-50、AC-50（方案 B）；plan.md#3.2 `/internal/course/impact-facts`。
 */
public record CourseImpactFactsVO(long courseSystemId, String academicYear, String versionNo,
                                  long courseTotal, long coursesWithSkillPoint,
                                  long attachmentTotal, long coursesWithAttachment) {
}
