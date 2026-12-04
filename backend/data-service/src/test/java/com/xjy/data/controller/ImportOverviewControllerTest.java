package com.xjy.data.controller;

import com.xjy.data.model.ImportOverviewVO;
import com.xjy.data.model.ImportTaskListItemVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.service.ImportOverviewService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T090：导入概览与任务管理接口契约测试。
 * Implements: spec.md#REQ-55、AC-58、AC-83；plan.md#3.2 /imports/overview、/imports/tasks。
 */
class ImportOverviewControllerTest {

    private ImportOverviewService importOverviewService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        importOverviewService = mock(ImportOverviewService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ImportOverviewController(importOverviewService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-83 导入概览接口：本周任务按状态分组 + 今日处理记录/去重后有效记录数 + 自动分析耗时（模型版本/队列优先级）")
    void ac83_overview_returnsContract() throws Exception {
        when(importOverviewService.overview())
                .thenReturn(new ImportOverviewVO(3, 1, 2, 120, 96, 45_000L, "model-v1", "HIGH"));

        mockMvc.perform(get("/api/v1/imports/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.weekCompletedCount").value(3))
                .andExpect(jsonPath("$.data.weekAnalyzingCount").value(1))
                .andExpect(jsonPath("$.data.weekPendingCount").value(2))
                .andExpect(jsonPath("$.data.todayProcessedRecords").value(120))
                .andExpect(jsonPath("$.data.todayValidRecords").value(96))
                .andExpect(jsonPath("$.data.analysisDurationMs").value(45_000))
                .andExpect(jsonPath("$.data.modelVersion").value("model-v1"))
                .andExpect(jsonPath("$.data.queuePriority").value("HIGH"));
    }

    @Test
    @DisplayName("AC-83 尚无自动分析记录：耗时/模型版本/队列优先级显式为 null，不伪造数值")
    void ac83_overview_noAnalysisExplicitNull() throws Exception {
        when(importOverviewService.overview())
                .thenReturn(new ImportOverviewVO(0, 0, 0, 0, 0, null, null, null));

        mockMvc.perform(get("/api/v1/imports/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.analysisDurationMs").value((Object) null))
                .andExpect(jsonPath("$.data.modelVersion").value((Object) null))
                .andExpect(jsonPath("$.data.queuePriority").value((Object) null));
    }

    @Test
    @DisplayName("AC-58 任务列表接口：keyword/status/分页透传，返回文件、时间、记录数、状态")
    void ac58_taskList_returnsPage() throws Exception {
        when(importOverviewService.tasks("jobs", "COMPLETED", 2, 5))
                .thenReturn(new PageVO<>(List.of(new ImportTaskListItemVO(7L, "IMP-20261127-007",
                        "jobs.xlsx", 10, "COMPLETED", LocalDateTime.of(2026, 11, 27, 9, 30))), 6L));

        mockMvc.perform(get("/api/v1/imports/tasks")
                        .param("keyword", "jobs")
                        .param("status", "COMPLETED")
                        .param("page", "2")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.records[0].id").value(7))
                .andExpect(jsonPath("$.data.records[0].taskCode").value("IMP-20261127-007"))
                .andExpect(jsonPath("$.data.records[0].fileName").value("jobs.xlsx"))
                .andExpect(jsonPath("$.data.records[0].totalRecords").value(10))
                .andExpect(jsonPath("$.data.records[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.records[0].createdAt").exists());

        verify(importOverviewService).tasks("jobs", "COMPLETED", 2, 5);
    }

    @Test
    @DisplayName("AC-58 任务列表未传查询条件：默认第 1 页每页 10 条")
    void ac58_taskList_defaultPaging() throws Exception {
        when(importOverviewService.tasks(null, null, 1, 10))
                .thenReturn(new PageVO<>(List.of(), 0L));

        mockMvc.perform(get("/api/v1/imports/tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        verify(importOverviewService).tasks(null, null, 1, 10);
    }

    @Test
    @DisplayName("AC-58 分页非法/未知状态：显式 400，不静默返回空页")
    void ac58_invalidQuery_rejected() throws Exception {
        when(importOverviewService.tasks(null, "UNKNOWN", 0, 10))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "未知任务状态：UNKNOWN"));

        mockMvc.perform(get("/api/v1/imports/tasks").param("status", "UNKNOWN").param("page", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
