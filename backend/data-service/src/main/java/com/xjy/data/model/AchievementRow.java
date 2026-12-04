package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 建设成果台账行（achievement_ledger item_kind=ACHIEVEMENT）。
 * Implements: spec.md#REQ-62、AC-64；plan.md#3.2 `/api/v1/achievements`。
 */
public record AchievementRow(String category, String achievementName, Integer yearlyCompleted,
                             Integer cumulative, String responsibleOrg, BigDecimal progressPct,
                             String achStatus) {
}
