package com.xjy.data.controller;

import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.PendingItemVO;
import com.xjy.data.service.TagPendingService;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 标签待处理事项接口契约测试（plan §3.2 /api/v1/skill-tags/pending-items）。
 * Implements: spec.md#REQ-07；plan.md#3.2。
 */
class TagPendingControllerTest {

    private TagPendingService tagPendingService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        tagPendingService = mock(TagPendingService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TagPendingController(tagPendingService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("REQ-07 待处理事项列表接口：返回同义词合并建议与低热度清理提醒")
    void req07_listPendingItems_returnsItems() throws Exception {
        when(tagPendingService.listPendingItems()).thenReturn(List.of(
                new PendingItemVO(11L, "SYNONYM_MERGE", 1L, List.of(2L, 3L), List.of(), "PENDING",
                        "大模型", List.of("LLM", "大模型应用"), List.of()),
                new PendingItemVO(12L, "LOW_HEAT_CLEAN", null, List.of(),
                        List.of(4L, 5L), "PENDING", null, List.of(),
                        List.of("低代码平台", "边缘计算"))));

        mockMvc.perform(get("/api/v1/skill-tags/pending-items"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data[0].id").value(11))
                .andExpect(jsonPath("$.data[0].itemType").value("SYNONYM_MERGE"))
                .andExpect(jsonPath("$.data[0].keepTagId").value(1))
                .andExpect(jsonPath("$.data[0].mergedTagIds[1]").value(3))
                .andExpect(jsonPath("$.data[1].itemType").value("LOW_HEAT_CLEAN"))
                .andExpect(jsonPath("$.data[1].lowHeatTagIds[0]").value(4));

        verify(tagPendingService).listPendingItems();
    }

    @Test
    @DisplayName("REQ-07 采纳同义词建议接口：进入合并流程并返回合并结果")
    void req07_accept_returnsMergeResult() throws Exception {
        when(tagPendingService.acceptSynonymMerge(eq(11L), eq(2L), eq("42")))
                .thenReturn(new MergeResultVO(2L, List.of(1L, 3L), 5));

        mockMvc.perform(post("/api/v1/skill-tags/pending-items/11/accept")
                        .header("X-User-Id", "42")
                        .contentType("application/json")
                        .content("{\"keepTagId\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.keepTagId").value(2))
                .andExpect(jsonPath("$.data.affectedMappingCount").value(5));

        verify(tagPendingService).acceptSynonymMerge(11L, 2L, "42");
    }

    @Test
    @DisplayName("REQ-07 采纳校验失败：显式 400")
    void req07_acceptInvalid_rejected() throws Exception {
        when(tagPendingService.acceptSynonymMerge(anyLong(), any(), any()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "保留标签必须属于建议同义词组"));

        mockMvc.perform(post("/api/v1/skill-tags/pending-items/11/accept")
                        .header("X-User-Id", "42")
                        .contentType("application/json")
                        .content("{\"keepTagId\":9}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
