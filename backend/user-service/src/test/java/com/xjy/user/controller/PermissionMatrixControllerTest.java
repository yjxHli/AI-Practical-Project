package com.xjy.user.controller;

import com.xjy.user.security.RolePermissionRegistry;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限矩阵只读接口契约测试（T031）。
 * Implements: spec.md#REQ-63、AC-75；plan.md#1.2 GAP-05、#3.2 /admin/permission-matrix。
 */
class PermissionMatrixControllerTest {

    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new PermissionMatrixController(new RolePermissionRegistry()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("AC-75 返回 17 项权限点 × 七类角色授权勾选视图（只读）")
    void ac75_returnsSeventeenPointsBySevenRoles() throws Exception {
        mockMvc.perform(get("/api/v1/admin/permission-matrix"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.roles.length()").value(7))
                .andExpect(jsonPath("$.data.roles[0].code").value("SYS_ADMIN"))
                .andExpect(jsonPath("$.data.roles[0].name").value("系统管理员"))
                .andExpect(jsonPath("$.data.roles[4].code").value("TEACHER"))
                .andExpect(jsonPath("$.data.permissions.length()").value(17))
                .andExpect(jsonPath("$.data.permissions[0].code").value("ACCOUNT_MANAGE"))
                .andExpect(jsonPath("$.data.permissions[0].label").value("账号管理"))
                .andExpect(jsonPath("$.data.permissions[0].grants[0]").value(true))
                .andExpect(jsonPath("$.data.permissions[0].grants[4]").value(false))
                .andExpect(jsonPath("$.data.permissions[14].code").value("AUDIT_VIEW"))
                .andExpect(jsonPath("$.data.permissions[14].grants[0]").value(true))
                .andExpect(jsonPath("$.data.permissions[14].grants[2]").value(true))
                .andExpect(jsonPath("$.data.permissions[14].grants[4]").value(false));
    }
}
