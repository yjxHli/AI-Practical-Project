package com.xjy.data.controller;

import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.service.InsightSuggestionService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T229：关联洞察转建议 API 契约测试（AC-45）。
 * 洞察编号经路径变量解析，生成知识技能点建议并返回 SuggestionItemVO；无数据/非法编号 400。
 * Implements: spec.md#REQ-44、AC-45；plan.md#3.2 `/api/v1/analysis/insights/{id}/to-suggestion`（v3.38.0）。
 */
@DisplayName("关联洞察转建议 API（REQ-44/AC-45）")
class InsightToSuggestionTest {

    private InsightSuggestionService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(InsightSuggestionService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new InsightController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-45 点击将关联洞察转为课程建议：生成一条知识技能点建议")
    void ac45_insightConvertedToSkillPointSuggestion() throws Exception {
        when(service.toSuggestion("PAIR-1-2")).thenReturn(new SuggestionItemVO(
                3L, "ADJ-20261130-003", "知识技能点", "高",
                "新增知识技能点组合「Java + Python」", List.of("Java", "Python"),
                "岗位与技能分析-最强技能组合：Java + Python", new BigDecimal("0"),
                "待确认", null, null, null, 1));

        mockMvc.perform(post("/api/v1/analysis/insights/PAIR-1-2/to-suggestion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.adjNo").value("ADJ-20261130-003"))
                .andExpect(jsonPath("$.data.type").value("知识技能点"))
                .andExpect(jsonPath("$.data.status").value("待确认"))
                .andExpect(jsonPath("$.data.dataTags[0]").value("Java"));
    }

    @Test
    @DisplayName("AC-45 无数据洞察转建议显式 400")
    void ac45_noDataInsightReturns400() throws Exception {
        when(service.toSuggestion("COURSE-NONE")).thenThrow(
                new ApiException(ErrorCode.PARAM_INVALID, "洞察无可用数据，无法转为建议: COURSE-NONE"));

        mockMvc.perform(post("/api/v1/analysis/insights/COURSE-NONE/to-suggestion"))
                .andExpect(status().isBadRequest());
    }
}
