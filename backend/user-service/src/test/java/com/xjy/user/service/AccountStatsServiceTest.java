package com.xjy.user.service;

import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountOverviewVO;
import com.xjy.user.model.RoleCountVO;
import com.xjy.user.model.SysAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 账号概览统计口径测试（T033）。
 * Implements: spec.md#REQ-64、AC-76（角色分布合计=账号总数）。
 */
class AccountStatsServiceTest {

    private final SysAccountMapper accountMapper = mock(SysAccountMapper.class);
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final AccountStatsService accountStatsService = new AccountStatsService(accountMapper, clock);

    @Test
    @DisplayName("AC-76 角色分布合计等于账号总数（含未分配角色）")
    void ac76_roleDistributionSumsToTotal() {
        when(accountMapper.selectList(any())).thenReturn(List.of(
                account(1L, "zhangsan", "张三", "TEACHER", LocalDateTime.of(2026, 11, 27, 9, 0)),
                account(2L, "lisi", "李四", "TEACHER", LocalDateTime.of(2026, 11, 26, 18, 0)),
                account(3L, "admin", "管理员", "SYS_ADMIN", null),
                account(4L, "ghost", "无角色", null, null)));

        AccountOverviewVO overview = accountStatsService.overview();

        assertThat(overview.totalAccounts()).isEqualTo(4);
        long distributionSum = overview.roleDistribution().stream().mapToLong(RoleCountVO::count).sum();
        assertThat(distributionSum).isEqualTo(overview.totalAccounts());
        assertThat(overview.roleDistribution())
                .contains(new RoleCountVO("TEACHER", "教师", 2))
                .contains(new RoleCountVO("SYS_ADMIN", "系统管理员", 1))
                .contains(new RoleCountVO("UNKNOWN", "未知角色", 1));
    }

    @Test
    @DisplayName("AC-76 今日在线：仅统计今日有登录记录的账号")
    void ac76_onlineToday_countsTodayLogins() {
        when(accountMapper.selectList(any())).thenReturn(List.of(
                account(1L, "zhangsan", "张三", "TEACHER", LocalDateTime.of(2026, 11, 27, 9, 0)),
                account(2L, "lisi", "李四", "TEACHER", LocalDateTime.of(2026, 11, 26, 18, 0)),
                account(3L, "admin", "管理员", "SYS_ADMIN", null)));

        AccountOverviewVO overview = accountStatsService.overview();

        assertThat(overview.onlineToday()).isEqualTo(1);
    }

    @Test
    @DisplayName("AC-76 最近登录：按登录时间倒序，未登录账号排后")
    void ac76_recentLogins_sortedByLastLoginDesc() {
        when(accountMapper.selectList(any())).thenReturn(List.of(
                account(1L, "zhangsan", "张三", "TEACHER", LocalDateTime.of(2026, 11, 27, 9, 0)),
                account(2L, "lisi", "李四", "TEACHER", LocalDateTime.of(2026, 11, 26, 18, 0)),
                account(3L, "admin", "管理员", "SYS_ADMIN", null)));

        AccountOverviewVO overview = accountStatsService.overview();

        assertThat(overview.recentLogins()).extracting(
                com.xjy.user.model.AccountLoginVO::id).containsExactly(1L, 2L, 3L);
    }

    private static SysAccount account(long id, String accountName, String name,
                                      String roleCode, LocalDateTime lastLoginAt) {
        SysAccount account = new SysAccount();
        account.setId(id);
        account.setAccountName(accountName);
        account.setName(name);
        account.setRoleCode(roleCode);
        account.setLastLoginAt(lastLoginAt);
        return account;
    }
}
