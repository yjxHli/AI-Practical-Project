package com.xjy.data.controller;

import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.model.SuggestionListVO;
import com.xjy.data.model.SuggestionListVO.SuggestionStats;
import com.xjy.data.service.SuggestionListService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T213：建议清单接口契约测试（AC-47）。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 `/api/v1/suggestions`。
 */
@DisplayName("建议清单 API（REQ-47/AC-47）")
class SuggestionListControllerTest {

    private SuggestionListService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionListService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SuggestionListController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-47 GET 清单返回统计卡与条目")
    void ac47_listReturnsStatsAndItems() throws Exception {
        when(service.list(null, null, null)).thenReturn(new SuggestionListVO(
                new SuggestionStats(3, 1, 1, 1, 2, 1, 0, 0, 1),
                List.of(new SuggestionItemVO(1L, "ADJ-20261130-001", "知识技能点", "高", "新增技能点",
                        List.of("Java"), "依据", null, "待确认", "软件学院", "2025级",
                        "软件工程专业", 1))));

        mockMvc.perform(get("/api/v1/suggestions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.total").value(3))
                .andExpect(jsonPath("$.data.stats.directionCount").value(1))
                .andExpect(jsonPath("$.data.stats.courseContentCount").value(1))
                .andExpect(jsonPath("$.data.stats.skillPointCount").value(1))
        .andExpect(jsonPath("$.data.stats.highPriorityCount").value(2))
        .andExpect(jsonPath("$.data.stats.directionNewCount").value(1))
        .andExpect(jsonPath("$.data.stats.courseRefactorCount").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value(1))
                .andExpect(jsonPath("$.data.items[0].status").value("待确认"))
                .andExpect(jsonPath("$.data.items[0].owner").value("软件学院"));
    }

    @Test
    @DisplayName("AC-47 类型/状态筛选参数下传")
    void ac47_filterParamsForwarded() throws Exception {
        when(service.list("DIRECTION", "PENDING", null)).thenReturn(new SuggestionListVO(
                new SuggestionStats(1, 1, 0, 0, 0, 0, 1, 0, 0), List.of()));

        mockMvc.perform(get("/api/v1/suggestions")
                        .param("type", "DIRECTION").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stats.directionCount").value(1))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    @DisplayName("REQ-47 关联报告筛选参数下传")
    void reportIdParamForwarded() throws Exception {
        when(service.list(null, null, 9L)).thenReturn(new SuggestionListVO(
                new SuggestionStats(3, 1, 1, 1, 0, 0, 1, 0, 1), List.of()));

        mockMvc.perform(get("/api/v1/suggestions").param("reportId", "9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    @DisplayName("AC-47 非法筛选参数：400")
    void ac47_invalidFilterIs400() throws Exception {
        when(service.list(any(), any(), any())).thenThrow(
                new ApiException(ErrorCode.PARAM_INVALID, "建议类型不支持: OTHER"));

        mockMvc.perform(get("/api/v1/suggestions").param("type", "OTHER"))
                .andExpect(status().isBadRequest());
    }
}
