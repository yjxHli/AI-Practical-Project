package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.SkillPointVO;
import com.xjy.curriculum.service.SkillPointService;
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
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T192：知识技能点 API 契约测试（AC-23）。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 `/courses/{cid}/skill-points`。
 */
@DisplayName("知识技能点 API（REQ-18/AC-23）")
class SkillPointControllerTest {

    private SkillPointService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(SkillPointService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SkillPointController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-23 POST 新建技能点返回关联标签与布鲁姆标签")
    void ac23_createReturnsTagsAndBloomLabel() throws Exception {
        when(service.create(eq(1L), any())).thenReturn(new SkillPointVO(21L, 1L, "SP01",
                "模块一", "掌握 JVM 内存模型", "能分析内存溢出", "APPLY", "应用",
                List.of(10L, 11L),
                List.of(new SkillPointVO.TagRef(10L, "Java", "技能"),
                        new SkillPointVO.TagRef(11L, "JVM", "技能"))));

        mockMvc.perform(post("/api/v1/courses/1/skill-points")
                        .contentType("application/json")
                        .content("{\"skillPointCode\":\"SP01\",\"moduleName\":\"模块一\","
                                + "\"pointName\":\"掌握 JVM 内存模型\",\"abilityGoal\":\"能分析内存溢出\","
                                + "\"bloomLevel\":\"APPLY\",\"tagSyncIds\":[10,11]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(21))
                .andExpect(jsonPath("$.data.bloomLevel").value("APPLY"))
                .andExpect(jsonPath("$.data.bloomLabel").value("应用"))
                .andExpect(jsonPath("$.data.tagSyncIds.length()").value(2));
    }

    @Test
    @DisplayName("AC-23 GET 技能点列表")
    void ac23_listReturnsSkillPoints() throws Exception {
        when(service.list(1L)).thenReturn(List.of(new SkillPointVO(21L, 1L, "SP01",
                null, "名称", null, "REMEMBER", "识记", List.of(), List.of())));

        mockMvc.perform(get("/api/v1/courses/1/skill-points"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].skillPointCode").value("SP01"));
    }
}
