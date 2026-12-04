package com.xjy.data.controller;

import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.model.SuggestionTaskAcceptedVO;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.data.service.SuggestionAdoptService;
import com.xjy.data.service.SuggestionGenerateService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T208：建议生成与进度 API 契约测试（AC-24/NFR-04）。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、NFR-04；plan.md#3.2 `/suggestions/generate`、`/tasks/{taskId}`。
 */
@DisplayName("建议生成与进度 API（REQ-19/NFR-04）")
class SuggestionControllerTest {

    private SuggestionGenerateService service;
    private SuggestionAdoptService adoptService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionGenerateService.class);
        adoptService = mock(SuggestionAdoptService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SuggestionController(service, adoptService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static final String BODY = "{\"academicYear\":\"2025-2026\",\"versionNo\":\"V1\","
            + "\"periodType\":\"QUARTER\",\"periodValue\":\"2026Q3\","
            + "\"scopes\":[\"DIRECTION\"],\"remark\":\"补充\"}";

    @Test
    @DisplayName("AC-24 POST 生成返回 taskId")
    void ac24_generateReturnsTaskId() throws Exception {
        when(service.generate(any())).thenReturn(new SuggestionTaskAcceptedVO("SUG-1"));

        mockMvc.perform(post("/api/v1/suggestions/generate")
                        .contentType("application/json").content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.taskId").value("SUG-1"));
    }

    @Test
    @DisplayName("AC-24 无数据/参数非法：400")
    void ac24_invalidIsBadRequest() throws Exception {
        when(service.generate(any())).thenThrow(
                new ApiException(ErrorCode.PARAM_INVALID, "无可分析数据：所选范围无岗位数据"));

        mockMvc.perform(post("/api/v1/suggestions/generate")
                        .contentType("application/json").content(BODY))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("NFR-04 GET 进度返回状态/进度/文案/创建时间")
    void nfr04_progressContract() throws Exception {
        when(service.progress("SUG-1")).thenReturn(new TaskProgressVO("SUG-1", "COMPLETED",
                100, "已完成", "2026-11-30T10:00:00"));

        mockMvc.perform(get("/api/v1/suggestions/tasks/SUG-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.taskId").value("SUG-1"))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.progressPercent").value(100))
                .andExpect(jsonPath("$.data.message").value("已完成"));
    }

    @Test
    @DisplayName("NFR-04 任务不存在：404")
    void nfr04_missingTaskIsNotFound() throws Exception {
        when(service.progress("SUG-404")).thenThrow(
                new ApiException(ErrorCode.NOT_FOUND, "建议生成任务不存在: SUG-404"));

        mockMvc.perform(get("/api/v1/suggestions/tasks/SUG-404"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("AC-26 采纳建议：返回已确认条目")
    void ac26_adoptReturnsConfirmedItem() throws Exception {
        when(adoptService.adopt(1L)).thenReturn(new SuggestionItemVO(1L, "ADJ-20261130-001",
                "知识技能点", "高", "新增技能点：Java", java.util.List.of("Java"),
                "岗位技能需求：Java", null, "已确认", "软件学院", "2025级", "软件工程专业", 2));

        mockMvc.perform(post("/api/v1/suggestions/1/adopt"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.adjNo").value("ADJ-20261130-001"))
                .andExpect(jsonPath("$.data.status").value("已确认"))
                .andExpect(jsonPath("$.data.version").value(2));
    }

    @Test
    @DisplayName("UH-15 采纳冲突：409")
    void uh15_adoptConflictIs409() throws Exception {
        when(adoptService.adopt(1L)).thenThrow(
                new ApiException(ErrorCode.CONFLICT, "建议已被其他操作更新，请刷新后重试"));

        mockMvc.perform(post("/api/v1/suggestions/1/adopt"))
                .andExpect(status().isConflict());
    }
}
