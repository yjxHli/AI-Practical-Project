package com.xjy.curriculum.model;

/**
 * 课程体系视图。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 CourseSystemVO。
 */
public record CourseSystemVO(
    Long id,
    String majorName,
    String academicYear,
    String versionNo,
    String remark) {
}
