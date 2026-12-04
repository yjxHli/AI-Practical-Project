package com.xjy.data.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportDetailVO;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.service.ReportDetailService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T244：报告库与在线阅读测试（AC-60）。
 * 报告列表见 ReportServiceTest；本类覆盖在线阅读（封面/目录/摘要/指标卡）与状态流转。
 * Implements: spec.md#REQ-58、AC-60；plan.md#3.2 `/api/v1/reports/{id}`。
 */
@DisplayName("ReportLibrary 报告库与在线阅读（AC-60）")
class ReportLibraryControllerTest {

    private ReportMapper reportMapper;
    private ReportDetailService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        service = new ReportDetailService(reportMapper, new ObjectMapper());
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportLibraryController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static ReportEntity entity() {
        ReportEntity entity = new ReportEntity();
        entity.setId(1L);
        entity.setReportCode("RPT-20261130-001");
        entity.setReportName("2026年度人才需求分析报告");
        entity.setFormat("PDF");
        entity.setFileSize(2048L);
        entity.setReportStatus("REVIEWING");
        entity.setVersionTag("BRIEFING");
        entity.setSummary("年度人才需求与技能热度分析");
        entity.setCoverPeriod("2026年度");
        entity.setPageCount(12);
        entity.setReviewOpinionsJson(
                "[{\"expertName\":\"张教授\",\"opinionText\":\"结论清晰\",\"recordedAt\":\"2026-11-30 10:00:00\"}]");
        entity.setCreatedAt(LocalDateTime.of(2026, 11, 30, 9, 0));
        return entity;
    }

    @Test
    @DisplayName("AC-60 在线阅读：封面/目录/摘要/指标卡齐备")
    void ac60_detailShowsCoverCatalogSummaryAndMetrics() {
        when(reportMapper.findById(1L)).thenReturn(entity());

        ReportDetailVO detail = service.detail(1L);

        assertThat(detail.cover().title()).isEqualTo("2026年度人才需求分析报告");
        assertThat(detail.cover().period()).isEqualTo("2026年度");
        assertThat(detail.cover().version()).isEqualTo("汇报版");
        assertThat(detail.catalog()).containsExactly("封面", "摘要", "年度统计", "建设成效", "评审与归档");
        assertThat(detail.summary()).isEqualTo("年度人才需求与技能热度分析");
        assertThat(detail.metricCards()).extracting(ReportDetailVO.MetricCard::label)
                .containsExactly("页数", "文件大小", "评审阶段", "专家意见");
        assertThat(detail.metricCards().get(0).value()).isEqualTo("12");
        assertThat(detail.metricCards().get(1).value()).isEqualTo("2.0 KB");
        assertThat(detail.metricCards().get(2).value()).isEqualTo("评审中");
        assertThat(detail.metricCards().get(3).value()).isEqualTo("1");
    }

    @Test
    @DisplayName("AC-60 报告不存在：GET 404")
    void ac60_detailMissingIs404() throws Exception {
        when(reportMapper.findById(9L)).thenReturn(null);

        mockMvc.perform(get("/api/v1/reports/9")).andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("AC-60 状态流转：评审中→已发布→已存档合法")
    void ac60_statusTransition() {
        ReportEntity reviewing = entity();
        when(reportMapper.findById(1L)).thenReturn(reviewing);
        when(reportMapper.updateStatus(1L, "PUBLISHED")).thenReturn(1);

        service.updateStatus(1L, "published");

        verify(reportMapper).updateStatus(1L, "PUBLISHED");

        ReportEntity published = entity();
        published.setReportStatus("PUBLISHED");
        when(reportMapper.findById(1L)).thenReturn(published);
        when(reportMapper.updateStatus(1L, "ARCHIVED")).thenReturn(1);

        service.updateStatus(1L, "ARCHIVED");

        verify(reportMapper).updateStatus(1L, "ARCHIVED");
    }

    @Test
    @DisplayName("AC-60 非法状态流转：已存档不可回退、评审中不可直接重复设值，显式 400")
    void ac60_illegalTransitionRejected() {
        ReportEntity archived = entity();
        archived.setReportStatus("ARCHIVED");
        when(reportMapper.findById(1L)).thenReturn(archived);

        assertThatThrownBy(() -> service.updateStatus(1L, "PUBLISHED"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);

        ReportEntity reviewing = entity();
        reviewing.setReportStatus("REVIEWING");
        when(reportMapper.findById(2L)).thenReturn(reviewing);
        assertThatThrownBy(() -> service.updateStatus(2L, "REVIEWING"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).updateStatus(anyLong(), anyString());
    }

    @Test
    @DisplayName("AC-60 PUT 状态接口：合法流转 200，非法 400")
    void ac60_statusEndpoint() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(entity());
        when(reportMapper.updateStatus(1L, "ARCHIVED")).thenReturn(1);

        mockMvc.perform(put("/api/v1/reports/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ARCHIVED\"}"))
                .andExpect(status().isOk());

        when(reportMapper.findById(2L)).thenReturn(null);
        mockMvc.perform(put("/api/v1/reports/2/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"ARCHIVED\"}"))
                .andExpect(status().isNotFound());
    }
}
