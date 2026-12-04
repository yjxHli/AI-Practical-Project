package com.xjy.ai.model;

import java.util.List;

/**
 * 建议分析输入（data-service `/internal/data/suggestion-input` 契约）。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
public record SuggestionInput(long sampleSize, List<HotSkill> hotSkills, List<Long> courseTagIds,
                              List<FamilyDemand> familyDemands) {

    /** 岗位侧标准技能需求。 */
    public record HotSkill(long stdTagId, String tagName, long demandCount) {
    }

    /** 岗位族需求分布。 */
    public record FamilyDemand(String jobFamily, long demand) {
    }
}
