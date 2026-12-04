package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.SkillTagCommand;
import com.xjy.data.model.SkillTagVO;
import com.xjy.data.service.SkillTagService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 标准技能标签维护接口契约测试（plan §3.2 /api/v1/skill-tags GET/POST/PUT）。
 * Implements: spec.md#REQ-07、AC-08；plan.md#3.2 /api/v1/skill-tags。
 */
class SkillTagControllerTest {

    private SkillTagService skillTagService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        skillTagService = mock(SkillTagService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new SkillTagController(skillTagService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-08 标签列表接口：搜索/筛选/分页透传，返回编码/名称/分类/关联岗位数/热度/同比/状态")
    void ac08_list_returnsPage() throws Exception {
        when(skillTagService.list("Java", "后端", "ACTIVE", "技能", 2, 5))
                .thenReturn(new PageVO<>(List.of(new SkillTagVO(1L, "SK-001", "Java", "技能",
                        "后端", 12L, 88.5, 10.0, "ACTIVE")), 6L));

        mockMvc.perform(get("/api/v1/skill-tags")
                        .param("keyword", "Java")
                        .param("category", "后端")
                        .param("status", "ACTIVE")
                        .param("tagType", "技能")
                        .param("page", "2")
                        .param("pageSize", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.total").value(6))
                .andExpect(jsonPath("$.data.records[0].id").value(1))
                .andExpect(jsonPath("$.data.records[0].tagCode").value("SK-001"))
                .andExpect(jsonPath("$.data.records[0].tagName").value("Java"))
                .andExpect(jsonPath("$.data.records[0].tagType").value("技能"))
                .andExpect(jsonPath("$.data.records[0].category").value("后端"))
                .andExpect(jsonPath("$.data.records[0].relatedJobCount").value(12))
                .andExpect(jsonPath("$.data.records[0].heatIndex").value(88.5))
                .andExpect(jsonPath("$.data.records[0].yoy").value(10.0))
                .andExpect(jsonPath("$.data.records[0].status").value("ACTIVE"));

        verify(skillTagService).list("Java", "后端", "ACTIVE", "技能", 2, 5);
    }

    @Test
    @DisplayName("AC-08 新增标签接口：保存即刻生效（返回首态 ACTIVE，无待审字段）")
    void ac08_create_returnsEffectiveTag() throws Exception {
        when(skillTagService.create(any())).thenReturn(new SkillTagVO(9L, "TOOL-LLM", "大模型",
                "工具", "AI平台", 0L, 0.0, 0.0, "ACTIVE"));

        mockMvc.perform(post("/api/v1/skill-tags")
                        .contentType("application/json")
                        .content("""
                                {"tagCode":"TOOL-LLM","tagName":"大模型","tagType":"工具","category":"AI平台"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.id").value(9))
                .andExpect(jsonPath("$.data.tagCode").value("TOOL-LLM"))
                .andExpect(jsonPath("$.data.status").value("ACTIVE"));

        ArgumentCaptor<SkillTagCommand> captor = ArgumentCaptor.forClass(SkillTagCommand.class);
        verify(skillTagService).create(captor.capture());
        assertThat(captor.getValue().tagType()).isEqualTo("工具");
        assertThat(captor.getValue().category()).isEqualTo("AI平台");
    }

    @Test
    @DisplayName("AC-08 修改标签接口：PUT /{id} 返回修改后标签")
    void ac08_update_returnsUpdatedTag() throws Exception {
        when(skillTagService.update(eq(3L), any())).thenReturn(new SkillTagVO(3L, "SK-001",
                "Java 开发", "技能", "服务端开发", 8L, 60.0, -5.0, "DISABLED"));

        mockMvc.perform(put("/api/v1/skill-tags/3")
                        .contentType("application/json")
                        .content("""
                                {"tagCode":"SK-001","tagName":"Java 开发","tagType":"技能",
                                 "category":"服务端开发","status":"DISABLED"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tagName").value("Java 开发"))
                .andExpect(jsonPath("$.data.status").value("DISABLED"));

        verify(skillTagService).update(eq(3L), any());
    }

    @Test
    @DisplayName("AC-08 非法标签类型/状态：显式 400")
    void ac08_invalidCommand_rejected() throws Exception {
        when(skillTagService.create(any()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "标签类型仅支持 技能/工具/工程能力"));

        mockMvc.perform(post("/api/v1/skill-tags")
                        .contentType("application/json")
                        .content("""
                                {"tagCode":"SK-X","tagName":"X","tagType":"未知","category":"分类"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value("标签类型仅支持 技能/工具/工程能力"));
    }

    @Test
    @DisplayName("AC-08 修改不存在的标签：显式 404")
    void ac08_updateMissing_notFound() throws Exception {
        when(skillTagService.update(eq(99L), any()))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "技能标签不存在: 99"));

        mockMvc.perform(put("/api/v1/skill-tags/99")
                        .contentType("application/json")
                        .content("""
                                {"tagCode":"SK-099","tagName":"缺失","tagType":"技能","category":"后端"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
