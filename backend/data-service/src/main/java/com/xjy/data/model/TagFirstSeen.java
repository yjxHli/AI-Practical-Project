package com.xjy.data.model;

import java.time.LocalDate;

/**
 * 技能标签首次出现日期（"新晋"判定依据：首次出现落在本期且入榜）。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2。
 */
public class TagFirstSeen {

    private Long tagId;
    private LocalDate firstDate;

    public TagFirstSeen() {
    }

    public TagFirstSeen(Long tagId, LocalDate firstDate) {
        this.tagId = tagId;
        this.firstDate = firstDate;
    }

    public Long getTagId() {
        return tagId;
    }

    public void setTagId(Long tagId) {
        this.tagId = tagId;
    }

    public LocalDate getFirstDate() {
        return firstDate;
    }

    public void setFirstDate(LocalDate firstDate) {
        this.firstDate = firstDate;
    }
}
