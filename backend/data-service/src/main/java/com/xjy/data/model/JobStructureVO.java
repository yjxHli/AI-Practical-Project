package com.xjy.data.model;

import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.util.List;

/**
 * 岗位需求结构响应：季度有效职位数+平均月薪组合图、城市需求 TOP6、岗位需求明细。
 * 紧缺指数=100×(0.6×需求量归一+0.4×薪资溢价归一)，状态≥70 紧缺/≥40 关注/<40 平稳；
 * 明细含岗位名称、需求量、同比、平均月薪、核心技能、紧缺指数与状态标签。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 JobStructureVO（v3.35.0）。
 */
public record JobStructureVO(
    SalaryCombo combo,
    CityDistribution cityDistribution,
    List<JobStructureItem> jobs,
    String dataScopeLabel) {

    /** 组合图：所选年 4 个季度有效职位数（柱）与平均月薪（折线，无数据为 null）。 */
    public record SalaryCombo(List<QuarterPoint> quarters) {
    }

    /** 季度点：label 形如 2026Q1；avgSalary 无薪资数据时为 null。 */
    public record QuarterPoint(String label, long jobCount, Double avgSalary) {
    }

    /** 城市需求分布：TOP6 城市占比、最高需求城市、TOP6 中最高增速与最高薪酬城市。 */
    public record CityDistribution(
        List<CityShare> topCities,
        String highestDemandCity,
        String highestGrowthCity,
        Double highestGrowthPercent,
        String highestSalaryCity,
        Double highestSalary) {
    }

    /** 城市条形：sharePercent 占范围有效职位总数（1 位小数），总数 0 时为 null。 */
    public record CityShare(String city, long jobCount, Double sharePercent) {
    }

    /** 核心技能标签引用：tagId 用于技能下钻，tagName 用于展示。 */
    public record CoreSkill(Long tagId, String tagName) {
    }

    /** 岗位明细项：同比无法计算时 computable=false；紧缺指数为 0-100。 */
    public record JobStructureItem(
        String jobName,
        long demandCount,
        ChangeRate yoy,
        Double avgSalary,
        List<String> coreSkills,
        List<CoreSkill> coreSkillTags,
        Double scarcityIndex,
        String scarcityStatus) {
    }
}
