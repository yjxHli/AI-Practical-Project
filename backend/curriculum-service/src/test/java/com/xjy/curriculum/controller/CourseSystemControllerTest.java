package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseSystemCommand;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.service.CourseSystemService;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T188：课程体系 API 契约测试（AC-21）。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 `/api/v1/course-systems`。
 */
@DisplayName("课程体系 API（REQ-16/AC-21）")
class CourseSystemControllerTest {

    private CourseSystemService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(CourseSystemService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new CourseSystemController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-21 POST 新建课程体系返回空目录版本视图")
    void ac21_createReturnsVersionView() throws Exception {
        when(service.create(any(), eq("system"))).thenReturn(
                new CourseSystemVO(1L, "软件工程", "2025-2026", "V1", "首版"));

        mockMvc.perform(post("/api/v1/course-systems")
                        .contentType("application/json")
                        .content("{\"majorName\":\"软件工程\",\"academicYear\":\"2025-2026\","
                                + "\"versionNo\":\"V1\",\"remark\":\"首版\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.majorName").value("软件工程"))
                .andExpect(jsonPath("$.data.academicYear").value("2025-2026"))
                .andExpect(jsonPath("$.data.versionNo").value("V1"));
    }

    @Test
    @DisplayName("AC-21 GET 按学年+版本筛选列表")
    void ac21_listFilters() throws Exception {
        when(service.list("2025-2026", "V2", 1, 20)).thenReturn(
                new PageVO<>(List.of(
                        new CourseSystemVO(2L, "软件工程", "2025-2026", "V2", null)), 1));

        mockMvc.perform(get("/api/v1/course-systems")
                        .param("academicYear", "2025-2026")
                        .param("versionNo", "V2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records.length()").value(1))
                .andExpect(jsonPath("$.data.records[0].versionNo").value("V2"));

        verify(service).list("2025-2026", "V2", 1, 20);
    }

    @Test
    @DisplayName("AC-21 课程体系不存在：404")
    void ac21_missingSystemIsNotFound() throws Exception {
        when(service.get(99L))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: 99"));

        mockMvc.perform(get("/api/v1/course-systems/99"))
                .andExpect(status().isNotFound());
    }
}
