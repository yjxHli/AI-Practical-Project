package com.xjy.data.model;

/**
 * 技能标签频次行（用于同比增速计算）。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2。
 */
public class TagFrequencyCount {

    private Long tagId;
    private long frequency;

    public TagFrequencyCount() {
    }

    public TagFrequencyCount(Long tagId, long frequency) {
        this.tagId = tagId;
        this.frequency = frequency;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public long getFrequency() {
        return frequency;
    }

    public void setFrequency(long frequency) {
        this.frequency = frequency;
    }
}
