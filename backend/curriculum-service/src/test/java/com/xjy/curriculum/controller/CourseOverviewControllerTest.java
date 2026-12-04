package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseOverviewVO;
import com.xjy.curriculum.service.CourseOverviewService;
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
 * T195：课程体系概览 API 契约测试（AC-52）。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 `/course-systems/{id}/overview`。
 */
@DisplayName("课程体系概览 API（REQ-52/AC-52）")
class CourseOverviewControllerTest {

    private CourseOverviewService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(CourseOverviewService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new CourseOverviewController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-52 GET 概览返回指标卡与知识图谱覆盖率")
    void ac52_overviewReturnsMetrics() throws Exception {
        CourseOverviewVO vo = new CourseOverviewVO(1L, "软件工程", "2025-2026", "V1", "首版",
                null, null, 4L,
                List.of(new CourseOverviewVO.CatalogCountVO("CORE", "专业核心课", 3L),
                        new CourseOverviewVO.CatalogCountVO("DIRECTION", "专业方向课", 0L),
                        new CourseOverviewVO.CatalogCountVO("PRACTICE", "实践课程", 1L)),
                5L, null, 4L, 1L, 40.0, 4L, 10L);
        when(service.overview(1L)).thenReturn(vo);

        mockMvc.perform(get("/api/v1/course-systems/1/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.courseSystemId").value(1))
                .andExpect(jsonPath("$.data.majorName").value("软件工程"))
                .andExpect(jsonPath("$.data.courseTotal").value(4))
                .andExpect(jsonPath("$.data.skillPointTotal").value(5))
                .andExpect(jsonPath("$.data.coursesByCatalog.length()").value(3))
                .andExpect(jsonPath("$.data.coursesByCatalog[0].catalog").value("CORE"))
                .andExpect(jsonPath("$.data.pendingUpdateSkillPointCount").value(4))
                .andExpect(jsonPath("$.data.highPriorityPendingCount").value(1))
                .andExpect(jsonPath("$.data.knowledgeGraphCoveragePercent").value(40.0))
                .andExpect(jsonPath("$.data.coveredIndustryTagCount").value(4))
                .andExpect(jsonPath("$.data.industryTagTotal").value(10));
    }

    @Test
    @DisplayName("AC-52 课程体系不存在：404")
    void ac52_missingSystemIsNotFound() throws Exception {
        when(service.overview(99L))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: 99"));

        mockMvc.perform(get("/api/v1/course-systems/99/overview"))
                .andExpect(status().isNotFound());
    }
}
