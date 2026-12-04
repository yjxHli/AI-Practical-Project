package com.xjy.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountLoginVO;
import com.xjy.user.model.AccountOverviewVO;
import com.xjy.user.model.RoleCountVO;
import com.xjy.user.model.SysAccount;
import com.xjy.user.security.RoleCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 账号概览统计：账号总数、今日在线数（今日有登录记录）、角色人数分布（合计=账号总数）、各账号最近登录时间。
 * Implements: spec.md#REQ-64、AC-76；plan.md#3.2 /api/v1/admin/accounts/overview。
 */
@Service
public class AccountStatsService {

    private static final String UNKNOWN_ROLE_CODE = "UNKNOWN";

    private final SysAccountMapper accountMapper;
    private final Clock clock;

    public AccountStatsService(SysAccountMapper accountMapper, Clock clock) {
        this.accountMapper = accountMapper;
        this.clock = clock;
    }

    public AccountOverviewVO overview() {
        List<SysAccount> accounts = accountMapper.selectList(Wrappers.<SysAccount>lambdaQuery());
        LocalDate today = LocalDate.now(clock);

        long onlineToday = accounts.stream()
                .filter(account -> account.getLastLoginAt() != null
                        && today.equals(account.getLastLoginAt().toLocalDate()))
                .count();

        return new AccountOverviewVO(accounts.size(), onlineToday,
                roleDistribution(accounts), recentLogins(accounts));
    }

    private static List<RoleCountVO> roleDistribution(List<SysAccount> accounts) {
        Map<String, Long> counts = new HashMap<>();
        for (SysAccount account : accounts) {
            String roleCode = account.getRoleCode() == null ? UNKNOWN_ROLE_CODE : account.getRoleCode();
            counts.merge(roleCode, 1L, Long::sum);
        }

        List<RoleCountVO> distribution = new ArrayList<>();
        long assigned = 0;
        for (RoleCode role : RoleCode.values()) {
            long count = counts.getOrDefault(role.name(), 0L);
            distribution.add(new RoleCountVO(role.name(), role.getDisplayName(), count));
            assigned += count;
        }
        long unassigned = accounts.size() - assigned;
        if (unassigned > 0) {
            distribution.add(new RoleCountVO(UNKNOWN_ROLE_CODE, "未知角色", unassigned));
        }
        return distribution;
    }

    private static List<AccountLoginVO> recentLogins(List<SysAccount> accounts) {
        return accounts.stream()
                .sorted(Comparator.comparing(SysAccount::getLastLoginAt,
                        Comparator.nullsLast(Comparator.<LocalDateTime>reverseOrder())))
                .map(account -> new AccountLoginVO(account.getId(), account.getName(),
                        account.getAccountName(), account.getLastLoginAt()))
                .toList();
    }
}
