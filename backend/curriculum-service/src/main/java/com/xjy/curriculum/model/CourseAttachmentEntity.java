package com.xjy.curriculum.model;

import java.time.LocalDateTime;

/**
 * 课程附件元数据（TABLE-47）：文件本体存本地磁盘（AD-07），本表仅存元数据。
 * Implements: spec.md#REQ-27、AC-32；db-design.md#TABLE-47。
 */
public class CourseAttachmentEntity {

    private Long id;
    private Long courseId;
    private String originalName;
    private String storedName;
    private String storedPath;
    private long fileSize;
    private LocalDateTime uploadedAt;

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

    public String getOriginalName() {
        return originalName;
    }

    public void setOriginalName(String originalName) {
        this.originalName = originalName;
    }

    public String getStoredName() {
        return storedName;
    }

    public void setStoredName(String storedName) {
        this.storedName = storedName;
    }

    public String getStoredPath() {
        return storedPath;
    }

    public void setStoredPath(String storedPath) {
        this.storedPath = storedPath;
    }

    public long getFileSize() {
        return fileSize;
    }

    public void setFileSize(long fileSize) {
        this.fileSize = fileSize;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }

    public void setUploadedAt(LocalDateTime uploadedAt) {
        this.uploadedAt = uploadedAt;
    }
}
