package com.xjy.data.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 近三年建设成效：分组柱状图（更新课程数/新增实践项目数/技能点覆盖率）与累计汇总。
 * 无台账数据的年度/指标显式为 null（不伪造）。
 * Implements: spec.md#REQ-60、AC-62；plan.md#3.2 `/api/v1/reports/three-year`。
 */
public record ThreeYearVO(int startYear, int endYear, List<YearPoint> years, Totals totals) {

    /** 单年度成效：课程更新数、新增实践项目数、技能点覆盖率（progress_pct 均值）。 */
    public record YearPoint(int year, Integer updatedCourseCount, Integer newPracticeProjectCount,
                            BigDecimal skillPointCoveragePercent) {
    }

    /** 三年累计汇总：合计更新课程数/新增实践项目数；覆盖率取有数据年度的均值。 */
    public record Totals(int updatedCourseCount, int newPracticeProjectCount,
                         BigDecimal skillPointCoveragePercent) {
    }
}
