package com.xjy.data.controller;

import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.data.service.TagMergeService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 标签合并接口契约测试（plan §3.2 POST /api/v1/skill-tags/merge）。
 * Implements: spec.md#REQ-07、AC-67；plan.md#3.2 /api/v1/skill-tags/merge。
 */
class TagMergeControllerTest {

    private TagMergeService tagMergeService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tagMergeService = mock(TagMergeService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TagMergeController(tagMergeService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-67 合并标签接口：提交保留标签与被合并标签，返回受影响映射数")
    void ac67_merge_returnsResult() throws Exception {
        when(tagMergeService.merge(any(), eq("42")))
                .thenReturn(new MergeResultVO(1L, List.of(2L, 3L), 7));

        mockMvc.perform(post("/api/v1/skill-tags/merge")
                        .header("X-User-Id", "42")
                        .contentType("application/json")
                        .content("{\"keepTagId\":1,\"mergedTagIds\":[2,3]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.keepTagId").value(1))
                .andExpect(jsonPath("$.data.mergedTagIds[0]").value(2))
                .andExpect(jsonPath("$.data.mergedTagIds[1]").value(3))
                .andExpect(jsonPath("$.data.affectedMappingCount").value(7));

        ArgumentCaptor<TagMergeCommand> captor = ArgumentCaptor.forClass(TagMergeCommand.class);
        verify(tagMergeService).merge(captor.capture(), eq("42"));
        assertThat(captor.getValue().keepTagId()).isEqualTo(1L);
        assertThat(captor.getValue().mergedTagIds()).containsExactly(2L, 3L);
    }

    @Test
    @DisplayName("AC-67 合并选项非法：显式 400，不做部分合并")
    void ac67_invalidMerge_rejected() throws Exception {
        when(tagMergeService.merge(any(), any()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "合并标签不能包含保留标签"));

        mockMvc.perform(post("/api/v1/skill-tags/merge")
                        .header("X-User-Id", "42")
                        .contentType("application/json")
                        .content("{\"keepTagId\":1,\"mergedTagIds\":[1]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
