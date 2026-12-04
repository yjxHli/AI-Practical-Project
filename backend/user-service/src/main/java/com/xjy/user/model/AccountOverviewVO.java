package com.xjy.user.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 账号概览视图（总数/今日在线/角色分布/各账号最近登录）。
 * Implements: spec.md#REQ-64、AC-76；plan.md#3.2 AccountOverviewVO。
 */
public record AccountOverviewVO(long totalAccounts, long onlineToday,
                                List<RoleCountVO> roleDistribution,
                                List<AccountLoginVO> recentLogins) {
}
