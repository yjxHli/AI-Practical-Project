package com.xjy.data.controller;

import com.xjy.data.model.ImportQualityVO;
import com.xjy.data.model.ImportResultVO;
import com.xjy.data.model.JobBriefVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.service.ImportResultService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T086：导入结果面板接口契约测试（ImportResultVO 与 plan §3.2 骨架一致）。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.2 /imports/tasks/{id}/result。
 */
class ImportResultControllerTest {

    private ImportResultService importResultService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        importResultService = mock(ImportResultService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ImportResultController(importResultService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static ImportResultVO sampleResult() {
        return new ImportResultVO(10, 6, 2, 1,
                new PageVO<>(List.of(
                        new JobBriefVO("Java开发工程师", "南京", "10-15K", List.of("Java"), true)), 6),
                new ImportQualityVO(80.0, 2, 1, "标注进行中"));
    }

    @Test
    @DisplayName("AC-80 结果面板接口：返回四统计标签、岗位分页（含原始技能标签）与四质量指标")
    void ac80_resultPanel_returnsContract() throws Exception {
        when(importResultService.result(1L, 1, 10)).thenReturn(sampleResult());

        mockMvc.perform(get("/api/v1/imports/tasks/1/result"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.totalRecords").value(10))
                .andExpect(jsonPath("$.data.validRecords").value(6))
                .andExpect(jsonPath("$.data.duplicateRecords").value(2))
                .andExpect(jsonPath("$.data.missingFieldRecords").value(1))
                .andExpect(jsonPath("$.data.jobPage.total").value(6))
                .andExpect(jsonPath("$.data.jobPage.records[0].jobName").value("Java开发工程师"))
                .andExpect(jsonPath("$.data.jobPage.records[0].city").value("南京"))
                .andExpect(jsonPath("$.data.jobPage.records[0].salary").value("10-15K"))
                .andExpect(jsonPath("$.data.jobPage.records[0].rawTags[0]").value("Java"))
                .andExpect(jsonPath("$.data.jobPage.records[0].validated").value(true))
                .andExpect(jsonPath("$.data.quality.requiredFieldCompleteRate").value(80.0))
                .andExpect(jsonPath("$.data.quality.duplicateJobCount").value(2))
                .andExpect(jsonPath("$.data.quality.abnormalSalaryCount").value(1))
                .andExpect(jsonPath("$.data.quality.tagNormalizationRate").value("标注进行中"));
    }

    @Test
    @DisplayName("AC-80 岗位列表分页参数透传：page/pageSize 生效")
    void ac80_jobPagePaging() throws Exception {
        when(importResultService.result(1L, 2, 5)).thenReturn(sampleResult());

        mockMvc.perform(get("/api/v1/imports/tasks/1/result")
                        .param("page", "2").param("pageSize", "5"))
                .andExpect(status().isOk());

        verify(importResultService).result(1L, 2, 5);
    }

    @Test
    @DisplayName("AC-80 任务不存在：结果面板显式 404")
    void ac80_taskMissing_notFound() throws Exception {
        when(importResultService.result(9L, 1, 10))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: 9"));

        mockMvc.perform(get("/api/v1/imports/tasks/9/result"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
