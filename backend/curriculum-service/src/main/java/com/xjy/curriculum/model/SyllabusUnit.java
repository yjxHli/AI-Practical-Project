package com.xjy.curriculum.model;

/**
 * 课程大纲教学单元（存 course.syllabus_json）。
 * Implements: spec.md#REQ-17、AC-22；db-design.md#TABLE-33。
 */
public record SyllabusUnit(String unitName, String content, Integer hours) {
}
