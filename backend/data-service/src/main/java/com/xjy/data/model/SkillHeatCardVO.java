package com.xjy.data.model;

import java.util.List;

/**
 * 技能标签热度卡响应：去重标签数、较上期新增数（首次出现判定）、紧缺项数、按月去重标签数量柱图。
 * Implements: spec.md#REQ-14、AC-18；plan.md#3.2 SkillHeatCardVO。
 */
public record SkillHeatCardVO(
    long distinctTagCount,
    long newTagCount,
    Long shortageCount,
    List<MonthlyTagPoint> monthlyTrend,
    boolean labelingInProgress) {

    /** 柱状图按月点：季度 3 个点、年度 12 个点，标签为 yyyy-MM。 */
    public record MonthlyTagPoint(String label, long count) {
    }
}
