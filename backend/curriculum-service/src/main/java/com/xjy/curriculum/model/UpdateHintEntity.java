package com.xjy.curriculum.model;

/**
 * 技能变化更新提示持久化实体（TABLE-40 update_hint）。
 * Implements: spec.md#REQ-54、ASM-16；db-design.md#TABLE-40。
 */
public class UpdateHintEntity {

    private String stdTagRef;
    private String skillName;
    private Double growthRate;
    private String courseCoverage;
    private String suggestionText;
    private boolean pendingUpdate;
    private boolean highPriority;

    public String getStdTagRef() {
        return stdTagRef;
    }

    public void setStdTagRef(String stdTagRef) {
        this.stdTagRef = stdTagRef;
    }

    public String getSkillName() {
        return skillName;
    }

    public void setSkillName(String skillName) {
        this.skillName = skillName;
    }

    public Double getGrowthRate() {
        return growthRate;
    }

    public void setGrowthRate(Double growthRate) {
        this.growthRate = growthRate;
    }

    public String getCourseCoverage() {
        return courseCoverage;
    }

    public void setCourseCoverage(String courseCoverage) {
        this.courseCoverage = courseCoverage;
    }

    public String getSuggestionText() {
        return suggestionText;
    }

    public void setSuggestionText(String suggestionText) {
        this.suggestionText = suggestionText;
    }

    public boolean isPendingUpdate() {
        return pendingUpdate;
    }

    public void setPendingUpdate(boolean pendingUpdate) {
        this.pendingUpdate = pendingUpdate;
    }

    public boolean isHighPriority() {
        return highPriority;
    }

    public void setHighPriority(boolean highPriority) {
        this.highPriority = highPriority;
    }
}
