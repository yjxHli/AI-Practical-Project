package com.xjy.user.controller;

import com.xjy.user.model.AccountOverviewVO;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.service.AccountStatsService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 账号概览统计接口。
 * Implements: plan.md#3.2 /api/v1/admin/accounts/overview；spec.md#REQ-64、AC-76。
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AccountOverviewController {

    private final AccountStatsService accountStatsService;
    private final PermissionChecker permissionChecker;

    public AccountOverviewController(AccountStatsService accountStatsService,
                                     PermissionChecker permissionChecker) {
        this.accountStatsService = accountStatsService;
        this.permissionChecker = permissionChecker;
    }

    @GetMapping("/overview")
    public Result<AccountOverviewVO> overview() {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        return Result.success(accountStatsService.overview());
    }
}
