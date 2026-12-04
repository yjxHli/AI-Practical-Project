package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.context.UserContext;
import com.xjy.user.model.AuditExportCommand;
import com.xjy.user.model.AuditLogVO;
import com.xjy.user.model.LoginRecordVO;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.service.AuditQueryService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 审计查询与报表导出接口契约测试（T039）。
 * Implements: spec.md#REQ-24、REQ-25、AC-30；plan.md#3.2 /api/v1/audit/**。
 */
class AuditControllerTest {

    private final AuditQueryService auditQueryService = mock(AuditQueryService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new AuditController(auditQueryService, new PermissionChecker()))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void loginAsAuditor() {
        UserContext.set(new UserContext.CurrentUser(3L, List.of("审计员"),
                List.of("审计查看", "审计导出"), "READONLY"));
    }

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    @DisplayName("AC-30 审计员查看操作日志：分页返回且只读")
    void ac30_auditorViewsOperationLogs() throws Exception {
        Page<AuditLogVO> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(new AuditLogVO(1L, 7L, "E001", "zhangsan",
                LocalDateTime.of(2026, 11, 27, 9, 0), "新建账号",
                "/api/v1/admin/accounts", "trace-1")));
        when(auditQueryService.operationLogs(isNull(), eq(1L), eq(10L))).thenReturn(page);

        mockMvc.perform(get("/api/v1/audit/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.records[0].operateContent").value("新建账号"))
                .andExpect(jsonPath("$.data.records[0].accountName").value("zhangsan"));
    }

    @Test
    @DisplayName("AC-30 审计员查看登录审计：分页返回登录结果")
    void ac30_auditorViewsLoginRecords() throws Exception {
        Page<LoginRecordVO> page = new Page<>(1, 10, 1);
        page.setRecords(List.of(new LoginRecordVO(2L, "zhangsan", "E001", "SUCCESS",
                "Chrome/Windows", LocalDateTime.of(2026, 11, 27, 8, 30), "登录成功", "trace-2")));
        when(auditQueryService.loginRecords(isNull(), eq(1L), eq(10L))).thenReturn(page);

        mockMvc.perform(get("/api/v1/audit/login-records"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].loginResult").value("SUCCESS"))
                .andExpect(jsonPath("$.data.records[0].operateTime").exists());
    }

    @Test
    @DisplayName("AC-30 审计员导出审计报表：返回文件流")
    void ac30_auditorExportsReportAsFileStream() throws Exception {
        byte[] csv = "账号,操作时间\r\nzhangsan,2026-11-27 09:00\r\n".getBytes(StandardCharsets.UTF_8);
        when(auditQueryService.export(any(AuditExportCommand.class))).thenReturn(csv);

        mockMvc.perform(post("/api/v1/audit/reports/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"OPERATION\",\"range\":30}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().bytes(csv));
    }

    @Test
    @DisplayName("AC-30 审计日志不可编辑、不可删除：写入口 403")
    void ac30_auditLogsAreNotEditableOrDeletable() throws Exception {
        mockMvc.perform(put("/api/v1/audit/logs/1").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mockMvc.perform(delete("/api/v1/audit/logs/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("AC-30 无审计查看权限：403")
    void ac30_withoutAuditViewPermission_forbidden() throws Exception {
        UserContext.set(new UserContext.CurrentUser(4L, List.of("教师"),
                List.of("资源下载"), "SCHOOL"));

        mockMvc.perform(get("/api/v1/audit/logs"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    @DisplayName("AC-30 无审计导出权限：导出 403")
    void ac30_withoutAuditExportPermission_forbidden() throws Exception {
        UserContext.set(new UserContext.CurrentUser(1L, List.of("系统管理员"),
                List.of("审计查看"), "ALL"));

        mockMvc.perform(post("/api/v1/audit/reports/export")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"OPERATION\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
}
