package com.xjy.user.controller;

import com.xjy.context.UserContext;
import com.xjy.user.model.AccountLoginVO;
import com.xjy.user.model.AccountOverviewVO;
import com.xjy.user.model.RoleCountVO;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.service.AccountStatsService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号概览接口契约测试（T033）。
 * Implements: spec.md#REQ-64、AC-76；plan.md#3.2 /api/v1/admin/accounts/overview。
 */
class AccountOverviewTest {

    private final AccountStatsService accountStatsService = mock(AccountStatsService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AccountOverviewController(accountStatsService, new PermissionChecker()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void loginAsSysAdmin() {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("账号管理"), "ALL"));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("AC-76 概览：账号总数/今日在线/角色分布/最近登录")
    void ac76_overview_returnsTotalsDistributionAndRecentLogins() throws Exception {
        when(accountStatsService.overview()).thenReturn(new AccountOverviewVO(3, 1,
                List.of(new RoleCountVO("SYS_ADMIN", "系统管理员", 1),
                        new RoleCountVO("TEACHER", "教师", 2)),
                List.of(new AccountLoginVO(1L, "张三", "zhangsan",
                        LocalDateTime.of(2026, 11, 27, 9, 0)))));

        mockMvc.perform(get("/api/v1/admin/accounts/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.totalAccounts").value(3))
                .andExpect(jsonPath("$.data.onlineToday").value(1))
                .andExpect(jsonPath("$.data.roleDistribution[0].roleName").value("系统管理员"))
                .andExpect(jsonPath("$.data.recentLogins[0].accountName").value("zhangsan"))
                .andExpect(jsonPath("$.data.recentLogins[0].lastLoginAt").exists());
    }

    @Test
    @DisplayName("AC-76 无账号管理权限：403")
    void overview_withoutPermission_forbidden() throws Exception {
        UserContext.set(new UserContext.CurrentUser(4L, List.of("教师"),
                List.of("资源下载"), "SCHOOL"));

        mockMvc.perform(get("/api/v1/admin/accounts/overview"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
