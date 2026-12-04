package com.xjy.curriculum.model;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 课程更新任务：记录课程内容/技能点/实践项目的更新诉求与完成期限。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{id}/update-tasks`。
 */
public class CourseUpdateTaskVO {

    private Long id;
    private Long courseId;
    private String updateType;
    private LocalDate dueDate;
    private String description;
    private String status;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getCourseId() {
        return courseId;
    }

    public void setCourseId(Long courseId) {
        this.courseId = courseId;
    }

    public String getUpdateType() {
        return updateType;
    }

    public void setUpdateType(String updateType) {
        this.updateType = updateType;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
