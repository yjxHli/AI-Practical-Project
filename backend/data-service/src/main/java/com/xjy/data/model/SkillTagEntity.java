package com.xjy.data.model;

/**
 * 标准技能标签实体（TABLE-20 std_skill_tag）：类型（技能/工具/工程能力）与独立分类两维度并存。
 * Implements: db-design.md#TABLE-20；spec.md#REQ-07、AC-08、CK-08。
 */
public class SkillTagEntity {

    private Long id;
    private String tagCode;
    private String tagName;
    private String tagType;
    private String category;
    private String status;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }
}
