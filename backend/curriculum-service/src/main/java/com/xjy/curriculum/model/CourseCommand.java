package com.xjy.curriculum.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 课程新建/维护命令。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 CourseCmd。
 */
public record CourseCommand(
    String courseName,
    String courseCode,
    String catalog,
    String semester,
    BigDecimal credits,
    Integer hours,
    String owner,
    String positioningGoal,
    List<SyllabusUnit> syllabus) {
}
