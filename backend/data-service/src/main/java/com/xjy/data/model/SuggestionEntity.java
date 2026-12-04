package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 专业调整建议行（adjustment_suggestion）。
 * Implements: spec.md#REQ-19~21；db-design.md TABLE-24。
 */
public class SuggestionEntity {
    private Long id;
    private String suggestionCode;
    private String suggestionType;
    private String priority;
    private String description;
    private String dataTagsJson;
    private String evidenceSource;
    private BigDecimal confidencePct;
    private String status;
    private String targetCourseSystemKey;
    private String responsibleOrg;
    private String targetGrade;
    private String impactScope;
    private String sourceType;
    private Integer version;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getSuggestionCode() {
        return suggestionCode;
    }

    public void setSuggestionCode(String suggestionCode) {
        this.suggestionCode = suggestionCode;
    }

    public String getSuggestionType() {
        return suggestionType;
    }

    public void setSuggestionType(String suggestionType) {
        this.suggestionType = suggestionType;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getDataTagsJson() {
        return dataTagsJson;
    }

    public void setDataTagsJson(String dataTagsJson) {
        this.dataTagsJson = dataTagsJson;
    }

    public String getEvidenceSource() {
        return evidenceSource;
    }

    public void setEvidenceSource(String evidenceSource) {
        this.evidenceSource = evidenceSource;
    }

    public BigDecimal getConfidencePct() {
        return confidencePct;
    }

    public void setConfidencePct(BigDecimal confidencePct) {
        this.confidencePct = confidencePct;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getTargetCourseSystemKey() {
        return targetCourseSystemKey;
    }

    public void setTargetCourseSystemKey(String targetCourseSystemKey) {
        this.targetCourseSystemKey = targetCourseSystemKey;
    }

    public String getResponsibleOrg() {
        return responsibleOrg;
    }

    public void setResponsibleOrg(String responsibleOrg) {
        this.responsibleOrg = responsibleOrg;
    }

    public String getTargetGrade() {
        return targetGrade;
    }

    public void setTargetGrade(String targetGrade) {
        this.targetGrade = targetGrade;
    }

    public String getImpactScope() {
        return impactScope;
    }

    public void setImpactScope(String impactScope) {
        this.impactScope = impactScope;
    }

    public String getSourceType() {
        return sourceType;
    }

    public void setSourceType(String sourceType) {
        this.sourceType = sourceType;
    }

    public Integer getVersion() {
        return version;
    }

    public void setVersion(Integer version) {
        this.version = version;
    }
}
