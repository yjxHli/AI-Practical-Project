package com.xjy.data.model;

import java.time.LocalDate;

/**
 * 数据质量问题记录：重复/字段缺失/行业未匹配。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 `/api/v1/quality/issues`。
 */
public class QualityIssueVO {

    private Long id;
    private String jobName;
    private String companyName;
    private String sourceChannel;
    private LocalDate publishDate;
    private String issueType;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getSourceChannel() {
        return sourceChannel;
    }

    public void setSourceChannel(String sourceChannel) {
        this.sourceChannel = sourceChannel;
    }

    public LocalDate getPublishDate() {
        return publishDate;
    }

    public void setPublishDate(LocalDate publishDate) {
        this.publishDate = publishDate;
    }

    public String getIssueType() {
        return issueType;
    }

    public void setIssueType(String issueType) {
        this.issueType = issueType;
    }
}
