package com.xjy.data.controller;

import com.xjy.data.model.SuggestionInputVO;
import com.xjy.data.service.SuggestionInputService;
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
 * T209：内部建议分析输入契约测试（AC-25）。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@DisplayName("内部建议分析输入 API（REQ-20/AC-25）")
class InternalSuggestionInputControllerTest {

    private SuggestionInputService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SuggestionInputService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InternalSuggestionInputController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-25 GET 分析输入返回样本量/技能需求/课程快照/岗位族需求")
    void ac25_returnsSuggestionInput() throws Exception {
        when(service.input("QUARTER", "2026Q3")).thenReturn(new SuggestionInputVO(15L,
                List.of(new SuggestionInputVO.HotSkillFact(1L, "Java", 10L)),
                List.of(2L),
                List.of(new SuggestionInputVO.FamilyDemandFact("SOFTWARE_RD", 15L))));

        mockMvc.perform(get("/internal/data/suggestion-input")
                        .param("periodType", "QUARTER").param("periodValue", "2026Q3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sampleSize").value(15))
                .andExpect(jsonPath("$.hotSkills[0].stdTagId").value(1))
                .andExpect(jsonPath("$.hotSkills[0].demandCount").value(10))
                .andExpect(jsonPath("$.courseTagIds[0]").value(2))
                .andExpect(jsonPath("$.familyDemands[0].jobFamily").value("SOFTWARE_RD"));
    }
}
