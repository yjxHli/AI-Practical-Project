package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 建设成果台账按年/类别的汇总行（achievement_ledger item_kind=ACHIEVEMENT）。
 * Implements: spec.md#REQ-59、REQ-60、REQ-62；plan.md#3.2 年度统计与近三年口径。
 */
public record CategoryAggregate(Integer year, String category, Integer yearlyCompleted,
                                Integer cumulative, BigDecimal avgProgress) {
}
