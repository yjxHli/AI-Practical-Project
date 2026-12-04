package com.xjy.data.model;

/**
 * 标准技能标签同步源，供 curriculum-service 刷新 tag_sync(tag_kind=STD) 副本。
 * Implements: spec.md#REQ-07、AC-08；plan.md#3.2 `/internal/data/tags`；db-design.md#TABLE-20/35。
 */
public record StdTagVO(long id, String tagCode, String tagName, String tagType) {
}
