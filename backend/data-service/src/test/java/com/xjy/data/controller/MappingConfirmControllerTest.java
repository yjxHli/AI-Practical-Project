package com.xjy.data.controller;

import com.xjy.data.model.CompanyIndustryCandidateVO;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.data.service.ImportValidateService;
import com.xjy.data.service.MappingConfirmService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 映射确认与放弃任务接口契约测试（补齐 plan §3.2 PUT/DELETE 入口）。
 * Implements: spec.md#REQ-04、AC-05、UH-02；plan.md#3.2 PUT /imports/tasks/{id}/mapping、DELETE /imports/tasks/{id}。
 */
class MappingConfirmControllerTest {

    private MappingConfirmService mappingConfirmService;
    private ImportValidateService importValidateService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mappingConfirmService = mock(MappingConfirmService.class);
        importValidateService = mock(ImportValidateService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(
                        new MappingConfirmController(mappingConfirmService, importValidateService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-05 保存映射：提交规则与企业行业后返回任务状态 PENDING（不自动校验入库）")
    void ac05_confirmMapping_returnsPendingTask() throws Exception {
        when(mappingConfirmService.confirm(eq(1L), any())).thenReturn(new ImportTaskVO(
                1L, "IMP-20261127-001", "jobs.xlsx", 25L, 2, "PENDING",
                List.of(new CompanyIndustryCandidateVO("A公司", "互联网", false))));

        mockMvc.perform(put("/api/v1/imports/tasks/1/mapping")
                        .contentType("application/json")
                        .content("""
                                {"rules":[{"sourceCol":"公司","targetField":"companyName","confirmed":true}],
                                 "companyIndustries":[{"companyName":"A公司","industry":"互联网","confirmed":true}]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.taskCode").value("IMP-20261127-001"))
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.companyIndustries[0].matchedIndustry").value("互联网"));

        ArgumentCaptor<MappingConfirmCommand> captor =
                ArgumentCaptor.forClass(MappingConfirmCommand.class);
        verify(mappingConfirmService).confirm(eq(1L), captor.capture());
        MappingConfirmCommand command = captor.getValue();
        assertThat(command.rules()).hasSize(1);
        assertThat(command.rules().get(0).targetField()).isEqualTo("companyName");
        assertThat(command.rules().get(0).confirmed()).isTrue();
        assertThat(command.companyIndustries()).hasSize(1);
        assertThat(command.companyIndustries().get(0).confirmed()).isTrue();
    }

    @Test
    @DisplayName("AC-05 开始数据校验：POST /validate 显式触发并返回校验统计")
    void ac05_startValidation_returnsStats() throws Exception {
        when(importValidateService.validate(1L)).thenReturn(
                new ImportValidateService.ValidationStats(2, 2, 2, 0, 0, 0));

        mockMvc.perform(post("/api/v1/imports/tasks/1/validate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.totalRecords").value(2))
                .andExpect(jsonPath("$.data.validRecords").value(2));

        verify(importValidateService).validate(1L);
    }

    @Test
    @DisplayName("AC-05 存在未确认字段/企业行业：显式 400，不进入校验入库")
    void ac05_unconfirmedMapping_rejected() throws Exception {
        when(mappingConfirmService.confirm(eq(1L), any()))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "企业行业未确认：A公司"));

        mockMvc.perform(put("/api/v1/imports/tasks/1/mapping")
                        .contentType("application/json")
                        .content("{\"rules\":[],\"companyIndustries\":[]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value("企业行业未确认：A公司"));
    }

    @Test
    @DisplayName("AC-05 放弃匹配：DELETE 待处理任务，导入终止且不产生入库数据")
    void ac05_discardPendingTask() throws Exception {
        mockMvc.perform(delete("/api/v1/imports/tasks/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));

        verify(mappingConfirmService).discard(1L);
    }

    @Test
    @DisplayName("AC-05 仅待处理任务可放弃：非待处理显式 409")
    void ac05_discardNonPending_conflict() throws Exception {
        doThrow(new ApiException(ErrorCode.CONFLICT, "仅待处理任务可确认或放弃映射，当前状态=PROCESSED"))
                .when(mappingConfirmService).discard(1L);

        mockMvc.perform(delete("/api/v1/imports/tasks/1"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));
    }
}
