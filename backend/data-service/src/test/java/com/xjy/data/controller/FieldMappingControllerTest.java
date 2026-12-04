package com.xjy.data.controller;

import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingViewVO;
import com.xjy.data.service.MappingViewService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T074：字段映射视图与自动匹配接口契约测试（plan §3.2 MappingViewVO）。
 * Implements: spec.md#REQ-04、AC-05、AC-78；plan.md#3.2 /imports/tasks/{id}/mapping[/automatch]。
 */
class FieldMappingControllerTest {

    private MappingViewService mappingViewService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mappingViewService = mock(MappingViewService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new FieldMappingController(mappingViewService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static MappingViewVO sampleView() {
        return new MappingViewVO("IMP-20261127-001", "jobs.xlsx", 1024L, 2,
                List.of("岗位名称", "工作地点", "行业"),
                List.of("Java开发", "南京", ""),
                List.of(new MappingRuleVO("岗位名称", "jobName", 100, "CACHE", "缓存复用（人工已确认）", false),
                        new MappingRuleVO("行业", "industry", 89, "AI", "同义匹配", true)),
                List.of(new MappingViewVO.CompanyIndustryView("A公司", "互联网", false),
                        new MappingViewVO.CompanyIndustryView("B公司", null, true)));
    }

    @Test
    @DisplayName("AC-78 字段映射视图：返回任务编码/表头/首行/rules（来源与置信度）/企业行业匹配结果")
    void ac78_getMapping_returnsContract() throws Exception {
        when(mappingViewService.view(1L)).thenReturn(sampleView());

        mockMvc.perform(get("/api/v1/imports/tasks/1/mapping"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.taskCode").value("IMP-20261127-001"))
                .andExpect(jsonPath("$.data.headers[0]").value("岗位名称"))
                .andExpect(jsonPath("$.data.firstRow[1]").value("南京"))
                .andExpect(jsonPath("$.data.rules[0].sourceCol").value("岗位名称"))
                .andExpect(jsonPath("$.data.rules[0].source").value("CACHE"))
                .andExpect(jsonPath("$.data.rules[0].confidence").value(100))
                .andExpect(jsonPath("$.data.rules[1].source").value("AI"))
                .andExpect(jsonPath("$.data.rules[1].confidence").value(89))
                .andExpect(jsonPath("$.data.rules[1].needConfirm").value(true))
                .andExpect(jsonPath("$.data.companyIndustries[0].matchedIndustry").value("互联网"))
                .andExpect(jsonPath("$.data.companyIndustries[1].companyName").value("B公司"))
                .andExpect(jsonPath("$.data.companyIndustries[1].needConfirm").value(true));

        verify(mappingViewService).view(1L);
    }

    @Test
    @DisplayName("AC-78 自动匹配剩余字段：POST automatch 返回同一映射视图")
    void ac78_automatch_returnsContract() throws Exception {
        when(mappingViewService.automatch(1L)).thenReturn(sampleView());

        mockMvc.perform(post("/api/v1/imports/tasks/1/mapping/automatch"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.taskCode").value("IMP-20261127-001"))
                .andExpect(jsonPath("$.data.rules.length()").value(2));

        verify(mappingViewService).automatch(1L);
    }

    @Test
    @DisplayName("AC-78 任务不存在：映射视图显式 404")
    void ac78_mappingTaskMissing_notFound() throws Exception {
        when(mappingViewService.view(9L))
                .thenThrow(new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: 9"));

        mockMvc.perform(get("/api/v1/imports/tasks/9/mapping"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
