package com.xjy.data.model;

import java.util.List;

/**
 * 技能热度趋势响应：核心技能季度热度折线、热度均值与升降技能统计、技能明细（含课程覆盖率/更新提示）。
 * 热度指数 0-100（C-09/ASM-10 同口径）；季度无该技能数据时 heatIndex 为 null，不伪造。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`（v3.36.0）。
 */
public record SkillTrendVO(
    List<SkillSeries> series,
    Summary summary,
    List<SkillDetail> details,
    String dataScopeLabel) {

    /** 核心技能折线：points 固定 4 个季度（所选年 Q1-Q4）。 */
    public record SkillSeries(
        Long tagId,
        String tagName,
        List<QuarterPoint> points) {
    }

    /** 季度点：label 形如 2026Q1；该季度无该技能数据时 heatIndex 为 null。 */
    public record QuarterPoint(String label, Double heatIndex) {
    }

    /** 统计：热度均值（无标签为 null）、上升/下降技能数、去重技能数。 */
    public record Summary(
        Double avgHeatIndex,
        long risingTagCount,
        long fallingTagCount,
        long distinctTagCount) {
    }

    /** 技能明细：同比 yoy（%）、关联岗位数与主要岗位 Top3、课程覆盖率（六态）与更新提示（无匹配为 null）。 */
    public record SkillDetail(
        Long tagId,
        String tagName,
        Double heatIndex,
        Double yoy,
        boolean isNew,
        long relatedJobCount,
        List<String> mainJobs,
        String courseCoverage,
        String updateHint) {
    }
}
