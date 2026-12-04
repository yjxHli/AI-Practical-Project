package com.xjy.data.controller;

import com.xjy.data.model.TagMappingCommand;
import com.xjy.data.model.UnmappedTagVO;
import com.xjy.data.service.TagMappingService;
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
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 标签映射与校正接口契约测试（plan §3.2 /api/v1/skill-tags/unmapped、/mappings/correct）。
 * Implements: spec.md#REQ-08、AC-09、AC-10；plan.md#3.2。
 */
class TagMappingControllerTest {

    private TagMappingService tagMappingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tagMappingService = mock(TagMappingService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TagMappingController(tagMappingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-09 未映射列表接口：显式标记“未映射”并保留原始/抽取来源")
    void ac09_listUnmapped_returnsExplicitStatus() throws Exception {
        when(tagMappingService.listUnmapped()).thenReturn(List.of(
                new UnmappedTagVO(7L, 70L, "LLM", "技能", "EXTRACTED", "UNMAPPED")));

        mockMvc.perform(get("/api/v1/skill-tags/unmapped"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].jobTagId").value(7))
                .andExpect(jsonPath("$.data[0].tagName").value("LLM"))
                .andExpect(jsonPath("$.data[0].tagSource").value("EXTRACTED"))
                .andExpect(jsonPath("$.data[0].mapStatus").value("UNMAPPED"));

        verify(tagMappingService).listUnmapped();
    }

    @Test
    @DisplayName("AC-10 标签校正接口：提交 tagId/standardTagId 与操作人，校正结果为准")
    void ac10_correctMapping_acceptsCommand() throws Exception {
        mockMvc.perform(post("/api/v1/skill-tags/mappings/correct")
                        .header("X-User-Id", "42")
                        .contentType("application/json")
                        .content("{\"tagId\":7,\"standardTagId\":3}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        ArgumentCaptor<TagMappingCommand> captor = ArgumentCaptor.forClass(TagMappingCommand.class);
        verify(tagMappingService).correct(captor.capture(), eq("42"));
        assertThat(captor.getValue().tagId()).isEqualTo(7L);
        assertThat(captor.getValue().standardTagId()).isEqualTo(3L);
    }

    @Test
    @DisplayName("AC-10 标签校正校验失败：显式 400")
    void ac10_correctMappingInvalid_rejected() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "缺少操作人（X-User-Id）"))
                .when(tagMappingService).correct(any(), any());

        mockMvc.perform(post("/api/v1/skill-tags/mappings/correct")
                        .contentType("application/json")
                        .content("{\"tagId\":7,\"standardTagId\":3}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
