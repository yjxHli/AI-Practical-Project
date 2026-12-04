package com.xjy.data.model;

import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.util.List;

/**
 * 岗位需求趋势响应：3 岗位族多折线（月度有效职位数存量）、底部各族当期总量与同比增速。
 * 月视图 12 个点、年视图 3 个点；预测年份 predicted=true，AI 推断失败 available=false 且 count=null。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 JobTrendVO。
 */
public record JobTrendVO(
    String view,
    List<FamilySeries> series,
    List<FamilySummary> summaries,
    String dataScopeLabel) {

    /** 单岗位族折线。 */
    public record FamilySeries(String jobFamily, List<TrendPoint> points) {
    }

    /**
     * 折线点：newJobs/periodOverPeriod=对比上一期新增岗位数与环比（基数缺失显式不可计算）；
     * predicted=AI 推断年份；available=false 时 count 必须为 null（不显示 0 冒充）。
     */
    public record TrendPoint(
        String label,
        Long count,
        Long newJobs,
        ChangeRate periodOverPeriod,
        boolean predicted,
        boolean available) {
    }

    /** 底部分类统计：当期总量 + 同比增速。 */
    public record FamilySummary(String jobFamily, long total, ChangeRate yoy) {
    }
}
