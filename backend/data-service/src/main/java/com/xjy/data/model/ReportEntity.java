package com.xjy.data.model;

import java.time.LocalDateTime;

/**
 * 报告行（report）。
 * Implements: spec.md#REQ-26、REQ-58；db-design.md TABLE-27。
 */
public class ReportEntity {
    private Long id;
    private String reportCode;
    private String reportName;
    private String format;
    private Long fileSize;
    private String reportStatus;
    private String versionTag;
    private String summary;
    private String coverPeriod;
    private Integer pageCount;
    private String objectKey;
    private String reviewProgressJson;
    private String reviewOpinionsJson;
    private LocalDateTime createdAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getReportCode() {
        return reportCode;
    }

    public void setReportCode(String reportCode) {
        this.reportCode = reportCode;
    }

    public String getReportName() {
        return reportName;
    }

    public void setReportName(String reportName) {
        this.reportName = reportName;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public Long getFileSize() {
        return fileSize;
    }

    public void setFileSize(Long fileSize) {
        this.fileSize = fileSize;
    }

    public String getReportStatus() {
        return reportStatus;
    }

    public void setReportStatus(String reportStatus) {
        this.reportStatus = reportStatus;
    }

    public String getVersionTag() {
        return versionTag;
    }

    public void setVersionTag(String versionTag) {
        this.versionTag = versionTag;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getCoverPeriod() {
        return coverPeriod;
    }

    public void setCoverPeriod(String coverPeriod) {
        this.coverPeriod = coverPeriod;
    }

    public Integer getPageCount() {
        return pageCount;
    }

    public void setPageCount(Integer pageCount) {
        this.pageCount = pageCount;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    public String getReviewProgressJson() {
        return reviewProgressJson;
    }

    public void setReviewProgressJson(String reviewProgressJson) {
        this.reviewProgressJson = reviewProgressJson;
    }

    public String getReviewOpinionsJson() {
        return reviewOpinionsJson;
    }

    public void setReviewOpinionsJson(String reviewOpinionsJson) {
        this.reviewOpinionsJson = reviewOpinionsJson;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
