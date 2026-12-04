package com.xjy.data.model;

/**
 * 岗位名称的技能标签计数行（核心技能要求数据来源）。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2。
 */
public class JobNameSkillCount {

    private String jobName;
    private Long tagId;
    private String skillName;
    private long count;

    public JobNameSkillCount() {
    }

    public JobNameSkillCount(String jobName, String skillName, long count) {
        this.jobName = jobName;
        this.skillName = skillName;
        this.count = count;
    }

    public JobNameSkillCount(String jobName, Long tagId, String skillName, long count) {
        this.jobName = jobName;
        this.tagId = tagId;
        this.skillName = skillName;
        this.count = count;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public String getSkillName() {
        return skillName;
    }

    public void setSkillName(String skillName) {
        this.skillName = skillName;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
