package com.xjy.curriculum.model;

/**
 * 课程体系标识（内部聚合查询用）。
 * Implements: spec.md#REQ-50；plan.md#3.2 `/internal/course/impact-facts`。
 */
public record CourseSystemRef(Long id, String academicYear, String versionNo) {
}
