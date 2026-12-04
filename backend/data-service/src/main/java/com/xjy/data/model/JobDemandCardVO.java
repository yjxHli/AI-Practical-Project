package com.xjy.data.model;

import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.util.List;

/**
 * 岗位需求总量卡响应：去重岗位数、同比/环比、微型趋势、数据口径标注。
 * Implements: spec.md#REQ-13、AC-14、AC-15、AC-16、AC-17；plan.md#3.2 JobDemandCardVO。
 */
public record JobDemandCardVO(
    long totalJobs,
    ChangeRate yoy,
    ChangeRate periodOverPeriod,
    List<TrendPoint> trend,
    String dataScopeLabel) {

    /** 微趋势点：季度按天（MM-dd），年度按月（yyyy-MM）。 */
    public record TrendPoint(String label, long count) {
    }
}
