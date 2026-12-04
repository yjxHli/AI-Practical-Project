package com.xjy.data.controller;

import com.xjy.data.model.AnalysisExportCmd;
import com.xjy.data.model.EngineInfoVO;
import com.xjy.data.service.AnalysisExportService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T231：分析导出与引擎信息 API 契约测试（AC-46）。
 * 导出返回 xlsx 文件流；引擎信息返回模型版本/样本数/运行状态。
 * Implements: spec.md#REQ-45、REQ-46、AC-46；plan.md#3.2 `/api/v1/analysis/exports`、`/engine-info`（v3.39.0）。
 */
@DisplayName("分析导出与引擎信息 API（REQ-45/46，AC-46）")
class AnalysisExportControllerTest {

    private static final String XLSX =
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private AnalysisExportService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(AnalysisExportService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new AnalysisExportController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-46 执行导出：对应 xlsx 文件可获得")
    void ac46_exportReturnsXlsxFile() throws Exception {
        when(service.export(any())).thenReturn(new AnalysisExportService.ExportFile(
                "analysis-JOB_DETAILS-2026.xlsx", new byte[]{1, 2, 3}));

        mockMvc.perform(post("/api/v1/analysis/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"JOB_DETAILS\",\"periodType\":\"YEAR\","
                                + "\"periodValue\":\"2026\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        containsString("analysis-JOB_DETAILS-2026.xlsx")))
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, containsString(XLSX)));
    }

    @Test
    @DisplayName("AC-46 导出类型非法：400")
    void ac46_invalidExportTypeReturns400() throws Exception {
        when(service.export(any())).thenThrow(
                new ApiException(ErrorCode.PARAM_INVALID, "导出类型不支持: OTHER"));

        mockMvc.perform(post("/api/v1/analysis/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"OTHER\",\"periodType\":\"YEAR\","
                                + "\"periodValue\":\"2026\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("AC-46 分析引擎信息可见（模型版本/样本数/状态）")
    void ac46_engineInfoVisible() throws Exception {
        when(service.engineInfo()).thenReturn(new EngineInfoVO("qwen-v1", 42L, "就绪"));

        mockMvc.perform(get("/api/v1/analysis/engine-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.modelVersion").value("qwen-v1"))
                .andExpect(jsonPath("$.data.sampleCount").value(42))
                .andExpect(jsonPath("$.data.status").value("就绪"));
    }
}
