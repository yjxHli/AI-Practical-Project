package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 最近导入任务摘要（文件、状态、创建时间），供看板数据覆盖与质量卡展示。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2。
 */
public class RecentImportTaskVO {

    private Long id;
    private String fileName;
    private String status;
    private LocalDateTime createdAt;

    public RecentImportTaskVO() {
    }

    public RecentImportTaskVO(Long id, String fileName, String status, LocalDateTime createdAt) {
        this.id = id;
        this.fileName = fileName;
        this.status = status;
        this.createdAt = createdAt;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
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
