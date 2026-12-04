package com.xjy.data.model;

/**
 * 标准技能标签-岗位名称聚合行：统计标签关联的不同岗位名称及出现次数。
 * 关联岗位数=同一标签的行数（按岗位名称分组后的去重数）。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`（v3.36.0）。
 */
public class TagJobNameCount {

    private Long tagId;
    private String jobName;
    private long count;

    public TagJobNameCount() {
    }

    public TagJobNameCount(Long tagId, String jobName, long count) {
        this.tagId = tagId;
        this.jobName = jobName;
        this.count = count;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
