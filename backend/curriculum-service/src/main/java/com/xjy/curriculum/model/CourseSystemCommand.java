package com.xjy.curriculum.model;

/**
 * 课程体系新建/维护命令。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 `/api/v1/course-systems`。
 */
public record CourseSystemCommand(
    String majorName,
    String academicYear,
    String versionNo,
    String remark) {
}
