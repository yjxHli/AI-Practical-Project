package com.xjy.data.model;

import java.util.List;

/**
 * 建议生成分析输入：有效职位样本量、岗位侧标准技能需求、课程技能快照、岗位族需求分布。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
public record SuggestionInputVO(long sampleSize, List<HotSkillFact> hotSkills,
                                List<Long> courseTagIds, List<FamilyDemandFact> familyDemands) {

    /** 岗位侧标准技能需求（stdTagId 与课程快照对齐）。 */
    public record HotSkillFact(long stdTagId, String tagName, long demandCount) {
    }

    /** 岗位族需求分布。 */
    public record FamilyDemandFact(String jobFamily, long demand) {
    }
}
