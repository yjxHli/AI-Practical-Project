package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.model.SyllabusUnit;
import com.xjy.curriculum.service.CourseService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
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
 * T190：课程维护 API 契约测试（AC-22）。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/course-systems/{id}/courses`。
 */
@DisplayName("课程维护 API（REQ-17/AC-22）")
class CourseControllerTest {

    private CourseService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(CourseService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new CourseController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-22 POST 课程直接生效并返回目录标签与大纲")
    void ac22_createReturnsCourseWithCatalogLabel() throws Exception {
        when(service.create(eq(1L), any(), eq("system"))).thenReturn(
                new CourseVO(11L, 1L, "Java程序设计", "CS101", "CORE", "专业核心课",
                        "2025-2026-1", new BigDecimal("3.5"), 48, "张老师",
                        "掌握 Java 开发能力", List.of(new SyllabusUnit("单元一", "Java 基础", 16))));

        mockMvc.perform(post("/api/v1/course-systems/1/courses")
                        .contentType("application/json")
                        .content("{\"courseName\":\"Java程序设计\",\"courseCode\":\"CS101\","
                                + "\"catalog\":\"CORE\",\"semester\":\"2025-2026-1\","
                                + "\"credits\":3.5,\"hours\":48,\"owner\":\"张老师\","
                                + "\"positioningGoal\":\"掌握 Java 开发能力\","
                                + "\"syllabus\":[{\"unitName\":\"单元一\",\"content\":\"Java 基础\","
                                + "\"hours\":16}]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(11))
                .andExpect(jsonPath("$.data.catalog").value("CORE"))
                .andExpect(jsonPath("$.data.catalogLabel").value("专业核心课"))
                .andExpect(jsonPath("$.data.syllabus.length()").value(1))
                .andExpect(jsonPath("$.data.syllabus[0].unitName").value("单元一"));
    }

    @Test
    @DisplayName("AC-22 GET 课程列表：目录筛选与搜索参与分页结果")
    void ac22_listByCatalogAndKeyword() throws Exception {
        when(service.list(1L, "CORE", "Java", 1, 20)).thenReturn(new PageVO<>(
                List.of(new CourseVO(11L, 1L, "Java程序设计", "CS101", "CORE", "专业核心课",
                        null, null, null, null, null, List.of())), 1));

        mockMvc.perform(get("/api/v1/course-systems/1/courses")
                        .param("catalog", "CORE")
                        .param("keyword", "Java"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].courseCode").value("CS101"));

        verify(service).list(1L, "CORE", "Java", 1, 20);
    }
}
