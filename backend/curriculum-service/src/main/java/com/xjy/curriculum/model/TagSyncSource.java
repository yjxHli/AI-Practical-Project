package com.xjy.curriculum.model;

import java.util.List;

/**
 * 课程侧标签同步源（data-service `/internal/data/tags` 契约）：
 * 产业技能标签=岗位侧去重标签；标准技能标签用于刷新 tag-changed 修改事件副本。
 * Implements: spec.md#REQ-53、REQ-07；plan.md#3.2 `/internal/data/tags`。
 */
public record TagSyncSource(List<IndustryTag> industryTags, List<StdTag> stdTags) {

    /** 产业技能标签（sourceTagRef=岗位侧标签名，tagCode 为空）。 */
    public record IndustryTag(String sourceTagRef, String tagName, String tagType) {
    }

    /** 标准技能标签。 */
    public record StdTag(long id, String tagCode, String tagName, String tagType) {
    }
}
