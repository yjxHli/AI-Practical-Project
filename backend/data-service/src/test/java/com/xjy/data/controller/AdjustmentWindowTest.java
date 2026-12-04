package com.xjy.data.controller;

import com.xjy.data.model.WindowVO;
import com.xjy.data.model.WindowVO.ReviewStageVO;
import com.xjy.data.service.AdjustmentWindowService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T217：调整窗口与评审进度 API 契约测试（AC-49）。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@DisplayName("调整窗口 API（REQ-49/AC-49）")
class AdjustmentWindowTest {

    private AdjustmentWindowService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(AdjustmentWindowService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AdjustmentWindowController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-49 GET 窗口返回起止/当前阶段/四级评审进度")
    void ac49_windowContract() throws Exception {
        when(service.window()).thenReturn(new WindowVO("2026 年度专业调整窗口",
                "2026-03-01", "2026-06-30", "课程委员会",
                List.of(new ReviewStageVO("系初审", "已完成", "2026-03-10", "软件工程系", 0),
                        new ReviewStageVO("课程委员会", "进行中", null, "课程委员会", 3))));

        mockMvc.perform(get("/api/v1/suggestions/adjustment-window"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.windowName").value("2026 年度专业调整窗口"))
                .andExpect(jsonPath("$.data.startDate").value("2026-03-01"))
                .andExpect(jsonPath("$.data.endDate").value("2026-06-30"))
                .andExpect(jsonPath("$.data.currentStage").value("课程委员会"))
                .andExpect(jsonPath("$.data.stages.length()").value(2))
                .andExpect(jsonPath("$.data.stages[0].reviewLevel").value("系初审"))
                .andExpect(jsonPath("$.data.stages[1].pendingCount").value(3));
    }

    @Test
    @DisplayName("AC-49 未配置窗口：404")
    void ac49_missingWindowIs404() throws Exception {
        when(service.window()).thenThrow(
                new ApiException(ErrorCode.NOT_FOUND, "尚未配置调整窗口"));

        mockMvc.perform(get("/api/v1/suggestions/adjustment-window"))
                .andExpect(status().isNotFound());
    }
}
