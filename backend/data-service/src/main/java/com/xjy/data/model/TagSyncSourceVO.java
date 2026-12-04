package com.xjy.data.model;

import java.util.List;

/**
 * 课程侧标签同步源：产业技能标签（岗位侧去重标签）+ 标准技能标签。
 * Implements: spec.md#REQ-53、REQ-07；plan.md#3.2 `/internal/data/tags`。
 */
public record TagSyncSourceVO(List<IndustryTagVO> industryTags, List<StdTagVO> stdTags) {
}
