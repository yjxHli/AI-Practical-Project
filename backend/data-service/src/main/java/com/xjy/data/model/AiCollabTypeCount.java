package com.xjy.data.model;

/**
 * AI 协同子类岗位计数行（来源 job_record.ai_collab_type）。
 * Implements: spec.md#REQ-30、AC-72；plan.md#3.2。
 */
public class AiCollabTypeCount {

    private String aiCollabType;
    private long count;

    public AiCollabTypeCount() {
    }

    public AiCollabTypeCount(String aiCollabType, long count) {
        this.aiCollabType = aiCollabType;
        this.count = count;
    }

    public String getAiCollabType() {
        return aiCollabType;
    }

    public void setAiCollabType(String aiCollabType) {
        this.aiCollabType = aiCollabType;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
