package com.xjy.curriculum.model;

import java.time.LocalDate;

/**
 * 课程更新任务创建命令：更新类型/说明必填，期望完成时间可选。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{id}/update-tasks`。
 */
public record CourseUpdateTaskCommand(String updateType, LocalDate dueDate, String description) {
}
