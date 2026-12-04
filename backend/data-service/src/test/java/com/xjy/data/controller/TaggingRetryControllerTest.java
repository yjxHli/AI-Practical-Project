package com.xjy.data.controller;

import com.xjy.data.service.TaggingRetryService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 打标失败重试接口契约测试。
 * Implements: plan.md#3.2 POST /api/v1/imports/tasks/{id}/ai-tagging/retry；spec.md#REQ-56、AC-57、AC-84。
 */
class TaggingRetryControllerTest {

    private TaggingRetryService taggingRetryService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        taggingRetryService = mock(TaggingRetryService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new TaggingRetryController(taggingRetryService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-57 打标失败重试：调用成功返回统一成功响应")
    void ac57_retry_returnsOk() throws Exception {
        mockMvc.perform(post("/api/v1/imports/tasks/5/ai-tagging/retry"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(taggingRetryService).retry(5L);
    }

    @Test
    @DisplayName("AC-57 非失败任务重试：显式 409，不做任何投递")
    void ac57_retryNonFailed_conflict() throws Exception {
        doThrow(new ApiException(ErrorCode.CONFLICT,
                "非法状态迁移：ANALYZING(分析中) → ANALYZING(分析中)"))
                .when(taggingRetryService).retry(5L);

        mockMvc.perform(post("/api/v1/imports/tasks/5/ai-tagging/retry"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }
}
