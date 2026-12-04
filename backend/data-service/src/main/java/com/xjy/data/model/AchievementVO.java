package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 年度建设成果台账条目：成果名称、本年完成、累计成果、责任单位、完成进度、状态。
 * Implements: spec.md#REQ-62、AC-64；plan.md#3.2 `/api/v1/achievements`。
 */
public record AchievementVO(String category, String categoryLabel, String achievementName,
                            Integer yearlyCompleted, Integer cumulative, String responsibleOrg,
                            BigDecimal progressPct, String achStatus) {
}
