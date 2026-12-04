package com.xjy.curriculum.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 课程视图（含目录中文标签与按单元大纲）。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 CourseVO。
 */
public record CourseVO(
    Long id,
    Long courseSystemId,
    String courseName,
    String courseCode,
    String catalog,
    String catalogLabel,
    String semester,
    BigDecimal credits,
    Integer hours,
    String owner,
    String positioningGoal,
    List<SyllabusUnit> syllabus) {
}
