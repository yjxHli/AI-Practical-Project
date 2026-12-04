package com.xjy.data.model;

/**
 * 产业技能标签（岗位侧去重技能标签），供 curriculum-service 同步至 tag_sync 副本。
 * sourceTagRef 为标签名（job_tag 原文派生，INV-03 原文保留）。
 * Implements: spec.md#REQ-53、AC-53；plan.md#3.2 `/internal/data/tags`；db-design.md#TABLE-19/35。
 */
public record IndustryTagVO(String sourceTagRef, String tagName, String tagType) {
}
