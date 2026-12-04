package com.xjy.data.controller;

import com.xjy.data.model.NotificationVO;
import com.xjy.data.model.SyncStatusVO;
import com.xjy.data.service.GlobalStatusService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.hamcrest.Matchers.nullValue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T055：全局功能 API（非搜索）契约测试。
 * Implements: spec.md#REQ-40；plan.md#3.2 /api/v1/global/notifications、/api/v1/global/data-sync-status。
 * 搜索接口由 T274/T275 的 GlobalSearchController 提供，此处不重复实现。
 */
class GlobalControllerTest {

    private final GlobalStatusService service = mock(GlobalStatusService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new GlobalController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("REQ-40 数据更新通知：返回最近导入完成/失败提醒（倒序）")
    void req40_notifications_returnsRecentImportUpdates() throws Exception {
        when(service.notifications()).thenReturn(List.of(
                new NotificationVO("IMP-20261120-001", "COMPLETED",
                        "数据导入完成：IMP-20261120-001（共 120 条记录）", LocalDateTime.of(2026, 11, 20, 10, 0)),
                new NotificationVO("IMP-20261119-002", "FAILED",
                        "数据导入失败：IMP-20261119-002", LocalDateTime.of(2026, 11, 19, 9, 30))));

        mockMvc.perform(get("/api/v1/global/notifications"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].taskCode").value("IMP-20261120-001"))
                .andExpect(jsonPath("$.data[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data[0].message").value("数据导入完成：IMP-20261120-001（共 120 条记录）"))
                .andExpect(jsonPath("$.data[1].status").value("FAILED"))
                .andExpect(jsonPath("$.data[1].message").value("数据导入失败：IMP-20261119-002"));

        verify(service).notifications();
    }

    @Test
    @DisplayName("REQ-40 数据同步状态：返回最近更新时间与「季度更新」标签")
    void req40_syncStatus_returnsLatestUpdateAndQuarterLabel() throws Exception {
        when(service.syncStatus())
                .thenReturn(new SyncStatusVO(LocalDateTime.of(2026, 11, 20, 10, 0), "季度更新"));

        mockMvc.perform(get("/api/v1/global/data-sync-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.lastUpdatedAt").exists())
                .andExpect(jsonPath("$.data.label").value("季度更新"));
    }

    @Test
    @DisplayName("REQ-40 无导入完成记录时：最近更新为空，仍展示「季度更新」标签（显式而非伪造时间）")
    void req40_syncStatus_withoutCompletedImports_keepsQuarterLabel() throws Exception {
        when(service.syncStatus()).thenReturn(new SyncStatusVO(null, "季度更新"));

        mockMvc.perform(get("/api/v1/global/data-sync-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.lastUpdatedAt").value(nullValue()))
                .andExpect(jsonPath("$.data.label").value("季度更新"));
    }
}
