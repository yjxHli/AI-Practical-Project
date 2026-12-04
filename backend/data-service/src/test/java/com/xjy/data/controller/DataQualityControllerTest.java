package com.xjy.data.controller;

import com.xjy.data.model.RecordUpdateCmd;
import com.xjy.data.service.DataQualityService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据质量管理接口契约测试（plan §3.2 /api/v1/data/records/**）。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2。
 */
class DataQualityControllerTest {

    private DataQualityService dataQualityService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        dataQualityService = mock(DataQualityService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new DataQualityController(dataQualityService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-59 编辑记录：PUT /api/v1/data/records/{id} 接收 RecordUpdateCmd")
    void ac59_updateRecord_acceptsCommand() throws Exception {
        mockMvc.perform(put("/api/v1/data/records/9")
                        .contentType("application/json")
                        .content("{\"companyName\":\"南京云创\",\"jobName\":\"Java 开发工程师\","
                                + "\"workLocation\":\"南京\",\"publishDate\":\"2026-11-20\","
                                + "\"industry\":\"软件\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        ArgumentCaptor<RecordUpdateCmd> captor = ArgumentCaptor.forClass(RecordUpdateCmd.class);
        verify(dataQualityService).update(eq(9L), captor.capture());
        assertThat(captor.getValue().companyName()).isEqualTo("南京云创");
        assertThat(captor.getValue().jobName()).isEqualTo("Java 开发工程师");
        assertThat(captor.getValue().workLocation()).isEqualTo("南京");
        assertThat(captor.getValue().publishDate()).isEqualTo("2026-11-20");
    }

    @Test
    @DisplayName("AC-59 编辑记录失败：业务校验异常映射 400")
    void ac59_updateRecordInvalid_mappedToBadRequest() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "缺失必填字段：公司名称"))
                .when(dataQualityService).update(anyLong(), any());

        mockMvc.perform(put("/api/v1/data/records/9")
                        .contentType("application/json")
                        .content("{\"companyName\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("AC-59 删除记录：DELETE /api/v1/data/records/{id}")
    void ac59_deleteRecord_routed() throws Exception {
        mockMvc.perform(delete("/api/v1/data/records/9"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(dataQualityService).delete(9L);
    }

    @Test
    @DisplayName("AC-59 删除记录不存在：显式 404")
    void ac59_deleteMissingRecord_mappedToNotFound() throws Exception {
        doThrow(new ApiException(ErrorCode.NOT_FOUND, "岗位记录不存在: 9"))
                .when(dataQualityService).delete(anyLong());

        mockMvc.perform(delete("/api/v1/data/records/9"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("AC-59 取消重复标记：PUT /api/v1/data/records/{id}/duplicate-flag 接收 {duplicate:false}")
    void ac59_unmarkDuplicate_acceptsFalse() throws Exception {
        mockMvc.perform(put("/api/v1/data/records/9/duplicate-flag")
                        .contentType("application/json")
                        .content("{\"duplicate\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        ArgumentCaptor<Boolean> captor = ArgumentCaptor.forClass(Boolean.class);
        verify(dataQualityService).setDuplicate(eq(9L), captor.capture());
        assertThat(captor.getValue()).isFalse();
    }

    @Test
    @DisplayName("AC-59 重新标记重复：PUT /api/v1/data/records/{id}/duplicate-flag 接收 {duplicate:true}")
    void ac59_markDuplicate_acceptsTrue() throws Exception {
        mockMvc.perform(put("/api/v1/data/records/9/duplicate-flag")
                        .contentType("application/json")
                        .content("{\"duplicate\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        ArgumentCaptor<Boolean> captor = ArgumentCaptor.forClass(Boolean.class);
        verify(dataQualityService).setDuplicate(eq(9L), captor.capture());
        assertThat(captor.getValue()).isTrue();
    }

    @Test
    @DisplayName("AC-59 重复标记参数缺失/非法：显式 400")
    void ac59_duplicateFlagInvalid_mappedToBadRequest() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "duplicate 不能为空"))
                .when(dataQualityService).setDuplicate(anyLong(), any());

        mockMvc.perform(put("/api/v1/data/records/9/duplicate-flag")
                        .contentType("application/json")
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
