package com.xjy.curriculum.model;

/**
 * 课程变更记录命令（TABLE-39 course_change_log）。
 * Implements: db-design.md#TABLE-39；spec.md#REQ-16、AC-21。
 */
public record CourseChangeLogCommand(
    String refType,
    long refId,
    String changeType,
    String changeSummary,
    String operator) {
}
