package com.xjy.data.model;

/**
 * 标准技能标签共现统计行：两标签在同一有效职位中共同出现的职位数。
 * 用于技能-岗位关联矩阵的技能组合关联度（Jaccard）计算。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`（v3.37.0）。
 */
public class TagPairCount {

    private Long tagId1;
    private Long tagId2;
    private long jobCount;

    public TagPairCount() {
    }

    public TagPairCount(Long tagId1, Long tagId2, long jobCount) {
        this.tagId1 = tagId1;
        this.tagId2 = tagId2;
        this.jobCount = jobCount;
    }

    public Long getTagId1() {
        return tagId1;
    }

    public void setTagId1(Long tagId1) {
        this.tagId1 = tagId1;
    }

    public Long getTagId2() {
        return tagId2;
    }

    public void setTagId2(Long tagId2) {
        this.tagId2 = tagId2;
    }

    public long getJobCount() {
        return jobCount;
    }

    public void setJobCount(long jobCount) {
        this.jobCount = jobCount;
    }
}
