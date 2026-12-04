package com.xjy.data.controller;

import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.service.ExportRenderer;
import com.xjy.data.service.ReportExportService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T266：报告导出接口测试（AC-89）。
 * Implements: spec.md#REQ-73、AC-89；plan.md#3.2 `/api/v1/reports/{id}/export`。
 */
@DisplayName("ReportExportController 报告导出接口（AC-89）")
class ReportExportControllerTest {

    private ReportMapper reportMapper;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        ReportExportService service = new ReportExportService(reportMapper, new ExportRenderer());
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportExportController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static ReportEntity report() {
        ReportEntity entity = new ReportEntity();
        entity.setId(1L);
        entity.setReportCode("RPT-20261130-001");
        entity.setReportName("2026年度人才需求分析报告");
        entity.setFormat("PDF");
        entity.setReportStatus("PUBLISHED");
        entity.setVersionTag("BRIEFING");
        entity.setSummary("年度人才需求与技能热度分析");
        entity.setCoverPeriod("2026年度");
        entity.setPageCount(12);
        entity.setCreatedAt(LocalDateTime.of(2026, 11, 30, 9, 0));
        return entity;
    }

    @Test
    @DisplayName("AC-89 GET 导出：返回 PDF/Excel 文件流与下载文件名")
    void ac89_download() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(report());

        byte[] pdf = mockMvc.perform(get("/api/v1/reports/1/export").param("format", "pdf"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ExportRenderer.PDF_CONTENT_TYPE))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"RPT-20261130-001.pdf\""))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(pdf, 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");

        mockMvc.perform(get("/api/v1/reports/1/export").param("format", "excel"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", ExportRenderer.EXCEL_CONTENT_TYPE))
                .andExpect(header().string("Content-Disposition",
                        "attachment; filename=\"RPT-20261130-001.xlsx\""));
    }

    @Test
    @DisplayName("AC-89 Word 格式：显式 400；报告不存在：404")
    void ac89_rejected() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(report());
        mockMvc.perform(get("/api/v1/reports/1/export").param("format", "word"))
                .andExpect(status().isBadRequest());

        when(reportMapper.findById(9L)).thenReturn(null);
        mockMvc.perform(get("/api/v1/reports/9/export").param("format", "pdf"))
                .andExpect(status().isNotFound());
    }
}
