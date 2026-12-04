package com.xjy.data.controller;

import com.xjy.data.model.TagOverviewVO;
import com.xjy.data.model.TagVersionVO;
import com.xjy.data.service.TagOverviewService;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T133：标签体系概览与版本记录接口契约测试。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview、/{id}/versions。
 */
class TagOverviewControllerTest {

    private TagOverviewService tagOverviewService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tagOverviewService = mock(TagOverviewService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TagOverviewController(tagOverviewService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("REQ-07 标签体系概览接口：返回各分类标签项数与占比")
    void req07_overview_returnsCategoryCountsAndRatios() throws Exception {
        when(tagOverviewService.overview()).thenReturn(new TagOverviewVO(4L, List.of(
                new TagOverviewVO.CategoryCount("AI", 1L, 25.0),
                new TagOverviewVO.CategoryCount("后端", 3L, 75.0))));

        mockMvc.perform(get("/api/v1/skill-tags/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.totalTags").value(4))
                .andExpect(jsonPath("$.data.categories[0].category").value("AI"))
                .andExpect(jsonPath("$.data.categories[0].tagCount").value(1))
                .andExpect(jsonPath("$.data.categories[0].ratio").value(25.0))
                .andExpect(jsonPath("$.data.categories[1].category").value("后端"))
                .andExpect(jsonPath("$.data.categories[1].ratio").value(75.0));

        verify(tagOverviewService).overview();
    }

    @Test
    @DisplayName("REQ-07 标签版本记录接口：返回变更类型/合并指向/操作人/时间与变更内容")
    void req07_versions_returnsChangeHistory() throws Exception {
        when(tagOverviewService.versions(1L)).thenReturn(List.of(
                new TagVersionVO(21L, "合并", 2L, 1L, null, "42", "2026-11-27 10:30:00"),
                new TagVersionVO(20L, "修改", null, null, null, "42", "2026-11-26 09:00:00")));

        mockMvc.perform(get("/api/v1/skill-tags/1/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].id").value(21))
                .andExpect(jsonPath("$.data[0].changeType").value("合并"))
                .andExpect(jsonPath("$.data[0].mergedFromTagId").value(2))
                .andExpect(jsonPath("$.data[0].mergedToTagId").value(1))
                .andExpect(jsonPath("$.data[0].operator").value("42"))
                .andExpect(jsonPath("$.data[0].createdAt").value("2026-11-27 10:30:00"))
                .andExpect(jsonPath("$.data[1].changeType").value("修改"));

        verify(tagOverviewService).versions(1L);
    }

    @Test
    @DisplayName("REQ-07 标签版本记录：标签不存在显式 404")
    void req07_versions_missingTagNotFound() throws Exception {
        when(tagOverviewService.versions(99L))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "技能标签不存在: 99"));

        mockMvc.perform(get("/api/v1/skill-tags/99/versions"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
