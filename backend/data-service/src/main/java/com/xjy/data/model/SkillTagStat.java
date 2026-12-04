package com.xjy.data.model;

/**
 * 技能标签当期统计行：频次（关键词出现次数）与标签岗位平均薪资。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2。
 */
public class SkillTagStat {

    private Long tagId;
    private String tagName;
    private long frequency;
    private Double avgSalary;

    public SkillTagStat() {
    }

    public SkillTagStat(Long tagId, String tagName, long frequency, Double avgSalary) {
        this.tagId = tagId;
        this.tagName = tagName;
        this.frequency = frequency;
        this.avgSalary = avgSalary;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public long getFrequency() {
        return frequency;
    }

    public void setFrequency(long frequency) {
        this.frequency = frequency;
    }

    public Double getAvgSalary() {
        return avgSalary;
    }

    public void setAvgSalary(Double avgSalary) {
        this.avgSalary = avgSalary;
    }
}
