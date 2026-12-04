package com.xjy.data.controller;

import com.xjy.data.model.SearchHitVO;
import com.xjy.data.service.GlobalSearchService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 全局检索接口契约测试。
 * Implements: spec.md#REQ-40；plan.md#3.77.0 /api/v1/global/search。
 */
class GlobalSearchControllerTest {

    private final GlobalSearchService service = mock(GlobalSearchService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new GlobalSearchController(service))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("REQ-40 检索接口：返回分类命中项")
    void req40_search_returnsHits() throws Exception {
        when(service.search("Java")).thenReturn(List.of(
                new SearchHitVO("JOB", "Java 开发工程师", "12 个有效岗位"),
                new SearchHitVO("SKILL", "Java", "技能 · 编程语言")));

        mockMvc.perform(get("/api/v1/global/search").param("keyword", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].type").value("JOB"))
                .andExpect(jsonPath("$.data[0].title").value("Java 开发工程师"))
                .andExpect(jsonPath("$.data[1].type").value("SKILL"));

        verify(service).search("Java");
    }

    @Test
    @DisplayName("REQ-40 关键词为空：返回 400 与语义化错误码")
    void req40_blankKeyword_returns400() throws Exception {
        when(service.search(null)).thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "搜索关键词不能为空"));

        mockMvc.perform(get("/api/v1/global/search"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value("搜索关键词不能为空"));
    }
}
