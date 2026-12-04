package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.ReportVO;
import com.xjy.data.service.ReportService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T242：报告编制接口契约测试（AC-32）。
 * Implements: spec.md#REQ-26、AC-32；plan.md#3.2 `/api/v1/reports`。
 */
@DisplayName("报告编制 API（REQ-26/AC-32）")
class ReportControllerTest {

    private ReportService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(ReportService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-32 POST 编制报告返回编号与默认评审中")
    void ac32_createReturnsCode() throws Exception {
        when(service.create(any())).thenReturn(new ReportVO(1L, "RPT-20261130-001", "年度报告",
                "PDF", "REVIEWING", "评审中", "BRIEFING", "汇报版", "简介", "2026年度", 10,
                2048L, null));

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportName\":\"年度报告\",\"format\":\"PDF\",\"versionTag\":\"BRIEFING\","
                                + "\"coverPeriod\":\"2026年度\",\"pageCount\":10,\"sourceType\":\"TEMPLATE\","
                                + "\"templateType\":\"ANNUAL\",\"year\":2026}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reportCode").value("RPT-20261130-001"))
                .andExpect(jsonPath("$.data.status").value("REVIEWING"))
                .andExpect(jsonPath("$.data.statusLabel").value("评审中"));
    }

    @Test
    @DisplayName("AC-32 GET 报告库列表返回记录与总数")
    void ac32_listReturnsPage() throws Exception {
        when(service.list(null)).thenReturn(new PageVO<>(List.of(new ReportVO(1L, "RPT-20261130-001",
                "年度报告", "PDF", "PUBLISHED", "已发布", "BRIEFING", "汇报版", "简介",
                "2026年度", 10, 2048L, null)), 1));

        mockMvc.perform(get("/api/v1/reports"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.records[0].reportName").value("年度报告"))
                .andExpect(jsonPath("$.data.records[0].status").value("PUBLISHED"));
    }

    @Test
    @DisplayName("AC-32 编制参数非法：400")
    void ac32_invalidCreateIs400() throws Exception {
        when(service.create(any())).thenThrow(new ApiException(ErrorCode.PARAM_INVALID,
                "报告格式不支持: WORD"));

        mockMvc.perform(post("/api/v1/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reportName\":\"报告\",\"format\":\"WORD\",\"versionTag\":\"BRIEFING\","
                                + "\"sourceType\":\"TEMPLATE\",\"templateType\":\"ANNUAL\"}"))
                .andExpect(status().isBadRequest());
    }
}
