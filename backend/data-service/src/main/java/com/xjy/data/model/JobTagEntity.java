package com.xjy.data.model;

/**
 * 岗位标签写入实体（TABLE-19 job_tag，AI 抽取标签只增保留，INV-03）。
 * 抽取标签携带 JD 原文依据（evidence_text）与 AI 相关信号（ai_signal），导入标签两者取默认值。
 * Implements: db-design.md#TABLE-19；spec.md#REQ-09、INV-03。
 */
public class JobTagEntity {

    private Long id;
    private Long jobId;
    private String tagName;
    private String tagType;
    private String tagSource;
    private String evidenceText;
    private int aiSignal;

    public JobTagEntity() {
    }

    /** 导入原始标签：无 AI 抽取依据，ai_signal 默认 0。 */
    public JobTagEntity(Long jobId, String tagName, String tagType, String tagSource) {
        this(jobId, tagName, tagType, tagSource, null, 0);
    }

    public JobTagEntity(Long jobId, String tagName, String tagType, String tagSource,
                        String evidenceText, int aiSignal) {
        this.jobId = jobId;
        this.tagName = tagName;
        this.tagType = tagType;
        this.tagSource = tagSource;
        this.evidenceText = evidenceText;
        this.aiSignal = aiSignal;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getJobId() {
        return jobId;
    }

    public void setJobId(Long jobId) {
        this.jobId = jobId;
    }

    public String getTagName() {
        return tagName;
    }

    public void setTagName(String tagName) {
        this.tagName = tagName;
    }

    public String getTagType() {
        return tagType;
    }

    public void setTagType(String tagType) {
        this.tagType = tagType;
    }

    public String getTagSource() {
        return tagSource;
    }

    public void setTagSource(String tagSource) {
        this.tagSource = tagSource;
    }

    public String getEvidenceText() {
        return evidenceText;
    }

    public void setEvidenceText(String evidenceText) {
        this.evidenceText = evidenceText;
    }

    public int getAiSignal() {
        return aiSignal;
    }

    public void setAiSignal(int aiSignal) {
        this.aiSignal = aiSignal;
    }
}
