package com.xjy.data.stats;

import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;

/**
 * 统计查询条件：统计口径范围 + 时间范围 + 筛选维度（区域/行业/岗位族）。
 * 时间归属=招聘需求发布时间；区域为长三角全域时不生成区域过滤条件。
 * Implements: spec.md#REQ-12、AC-14、INV-06；plan.md#2.4、#3.2、#4.3。
 */
public record StatsCriteria(
    Scope scope,
    LocalDate start,
    LocalDate end,
    String region,
    String industry,
    String jobFamily) {

    public StatsCriteria {
        if (scope == null) {
            throw new IllegalArgumentException("统计口径范围不能为空");
        }
    }

    /** 由统一筛选构造统计条件；长三角全域不生成区域过滤。 */
    public static StatsCriteria of(Scope scope, LocalDate start, LocalDate end, DashboardFilter filter) {
        return new StatsCriteria(
            scope,
            start,
            end,
            filter.allYangtzeDelta() ? null : filter.region(),
            filter.industry(),
            filter.jobFamily());
    }
}
