package com.xjy.data.model;

import java.math.BigDecimal;
import java.util.List;

/**
 * 年度统计卡与关键结论：建议执行率、课程更新完成率、实践项目成果、结论列表。
 * 比率以百分比表示（1 位小数），分母为 0 时为 null（不伪造）。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-stats`。
 */
public record AnnualStatsVO(int year, RatioCard suggestionExecution, RatioCard courseUpdateCompletion,
                            PracticeCard practiceProject, List<KeyConclusion> conclusions) {

    /** 比率卡：percent 为百分比数值（如 75.0），分母 0 时 null；numerator/denominator 为真实计数。 */
    public record RatioCard(BigDecimal percent, long numerator, long denominator) {
    }

    /** 实践项目成果卡：本年完成/累计与资源完备度（该类别完成进度均值）。无台账数据时均为 null。 */
    public record PracticeCard(Integer yearlyCompleted, Integer cumulative,
                               BigDecimal resourceCompletenessPercent) {
    }
}
