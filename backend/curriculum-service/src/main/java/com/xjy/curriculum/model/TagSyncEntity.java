package com.xjy.curriculum.model;

import java.time.LocalDateTime;

/**
 * 技能标签同步副本（TABLE-35）：tag_kind 区分标准（STD）/ 产业（INDUSTRY）。
 * 标准副本由 tag-changed 事件维护；产业副本由"同步产业技能标签"（REQ-53）维护。
 * Implements: spec.md#REQ-53、AC-53；db-design.md#TABLE-35。
 */
public class TagSyncEntity {

    private Long id;
    private String tagKind;
    private String sourceTagRef;
    private String tagCode;
    private String tagName;
    private String tagType;
    private LocalDateTime syncedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTagKind() {
        return tagKind;
    }

    public void setTagKind(String tagKind) {
        this.tagKind = tagKind;
    }

    public String getSourceTagRef() {
        return sourceTagRef;
    }

    public void setSourceTagRef(String sourceTagRef) {
        this.sourceTagRef = sourceTagRef;
    }

    public String getTagCode() {
        return tagCode;
    }

    public void setTagCode(String tagCode) {
        this.tagCode = tagCode;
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

    public LocalDateTime getSyncedAt() {
        return syncedAt;
    }

    public void setSyncedAt(LocalDateTime syncedAt) {
        this.syncedAt = syncedAt;
    }
}
