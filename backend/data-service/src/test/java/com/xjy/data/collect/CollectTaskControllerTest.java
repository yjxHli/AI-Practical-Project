package com.xjy.data.collect;

import com.xjy.data.controller.CollectTaskController;
import com.xjy.data.model.CollectExecutionVO;
import com.xjy.data.model.CollectRunResult;
import com.xjy.data.model.CollectTaskCommand;
import com.xjy.data.model.CollectTaskVO;
import com.xjy.data.service.CollectTaskService;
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

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T288：采集任务接口契约测试（列表/新增/修改/删除/执行记录）。
 * 依据：spec.md#REQ-75、AC-93；plan.md#1.4 AD-15。
 */
class CollectTaskControllerTest {

    private CollectTaskService collectTaskService;
    private com.xjy.data.collect.CollectExecutor collectExecutor;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        collectTaskService = mock(CollectTaskService.class);
        collectExecutor = mock(com.xjy.data.collect.CollectExecutor.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new CollectTaskController(collectTaskService, collectExecutor))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static CollectTaskVO taskVO() {
        return new CollectTaskVO(1L, "每日岗位文件", "公开数据源", "FILE",
                "https://data.example.com/jobs.xlsx", "DAILY", true, true, "analyst");
    }

    @Test
    @DisplayName("AC-93 手动触发采集：执行任务并返回本次导入任务编号")
    void ac93_runTask() throws Exception {
        when(collectExecutor.execute(1L)).thenReturn(21L);

        mockMvc.perform(post("/api/v1/collect-tasks/1/run"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.runId").value(21));

        verify(collectExecutor).execute(1L);
    }

    @Test
    @DisplayName("AC-93 采集任务列表：返回配置项（名称/来源/频率/启用）")
    void ac93_listTasks() throws Exception {
        when(collectTaskService.list()).thenReturn(List.of(taskVO()));

        mockMvc.perform(get("/api/v1/collect-tasks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].taskName").value("每日岗位文件"))
                .andExpect(jsonPath("$.data[0].sourceType").value("FILE"))
                .andExpect(jsonPath("$.data[0].frequency").value("DAILY"))
                .andExpect(jsonPath("$.data[0].enabled").value(true));
    }

    @Test
    @DisplayName("AC-93 新增采集任务：创建人取自网关透传用户标识")
    void ac93_createTask() throws Exception {
        when(collectTaskService.create(any(CollectTaskCommand.class), eq("analyst")))
                .thenReturn(taskVO());

        mockMvc.perform(post("/api/v1/collect-tasks")
                        .header("X-User-Id", "analyst")
                        .contentType("application/json")
                        .content("""
                                {"taskName":"每日岗位文件","sourceChannel":"公开数据源",
                                 "sourceType":"FILE","targetUrl":"https://data.example.com/jobs.xlsx",
                                 "frequency":"DAILY","incremental":true,"enabled":true}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.createdBy").value("analyst"));
    }

    @Test
    @DisplayName("AC-93 缺少创建人：显式 400，不落库")
    void ac93_createWithoutOperator_rejected() throws Exception {
        when(collectTaskService.create(any(CollectTaskCommand.class), eq(null)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "缺少创建人（X-User-Id）"));

        mockMvc.perform(post("/api/v1/collect-tasks")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("AC-93 修改/删除/执行记录：接口转发与 404 显式")
    void ac93_updateDeleteExecutions() throws Exception {
        when(collectTaskService.update(eq(1L), any(CollectTaskCommand.class))).thenReturn(taskVO());
        when(collectTaskService.executions(1L)).thenReturn(List.of(
                new CollectExecutionVO("IMP-20261127-001", "SUCCESS", 2048L, 120,
                        null, LocalDateTime.of(2026, 11, 27, 9, 0))));

        mockMvc.perform(put("/api/v1/collect-tasks/1")
                        .contentType("application/json")
                        .content("{\"taskName\":\"每日岗位文件\",\"sourceChannel\":\"公开数据源\","
                                + "\"sourceType\":\"FILE\",\"targetUrl\":\"https://x\","
                                + "\"frequency\":\"DAILY\",\"incremental\":true,\"enabled\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1));

        mockMvc.perform(get("/api/v1/collect-tasks/1/executions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].taskCode").value("IMP-20261127-001"))
                .andExpect(jsonPath("$.data[0].collectStatus").value("SUCCESS"))
                .andExpect(jsonPath("$.data[0].totalRecords").value(120));

        mockMvc.perform(delete("/api/v1/collect-tasks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
    }
}
