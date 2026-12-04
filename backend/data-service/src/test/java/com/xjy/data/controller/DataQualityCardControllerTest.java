package com.xjy.data.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.data.model.DataQualityCardVO;
import com.xjy.data.model.RecentImportTaskVO;
import com.xjy.data.service.DataQualityCardService;
import com.xjy.web.GlobalExceptionHandler;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T172 数据覆盖与质量卡 API 契约测试（AC-38）：副标题、渠道统计、质量百分比、最近导入与报告下载入口。
 * 口径由 DataQualityCardServiceTest 覆盖；本测试只验证控制器装配与响应字段。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 `/api/v1/dashboard/data-quality`。
 */
@DisplayName("数据覆盖与质量卡 API（REQ-36/AC-38）")
class DataQualityCardControllerTest {

  private DataQualityCardService dataQualityCardService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    dataQualityCardService = mock(DataQualityCardService.class);
    mockMvc = MockMvcBuilders.standaloneSetup(
            new DataQualityCardController(dataQualityCardService))
        .setControllerAdvice(new GlobalExceptionHandler())
        .build();
  }

  @Test
  @DisplayName("AC-38 返回导入渠道统计与质量评分；无外部数据源分类/覆盖率字段")
  void ac38_returnsDataQualityCardContract() throws Exception {
    when(dataQualityCardService.card()).thenReturn(new DataQualityCardVO(
        "数据来源：导入 · 最近导入 10:30",
        List.of(
            new DataQualityCardVO.ChannelStat("人工导入", 3, 100),
            new DataQualityCardVO.ChannelStat("采集任务", 2, 50),
            new DataQualityCardVO.ChannelStat("手工补录", 4, 7)),
        100,
        62,
        62.0,
        List.of(new RecentImportTaskVO(9L, "jobs.xlsx", "COMPLETED",
            LocalDateTime.of(2026, 11, 29, 10, 0))),
        "/api/v1/data/reports/data-quality"));

    mockMvc.perform(get("/api/v1/dashboard/data-quality"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.data.subtitle").value("数据来源：导入 · 最近导入 10:30"))
        .andExpect(jsonPath("$.data.channels.length()").value(3))
        .andExpect(jsonPath("$.data.channels[0].channel").value("人工导入"))
        .andExpect(jsonPath("$.data.channels[0].batchCount").value(3))
        .andExpect(jsonPath("$.data.channels[0].recordCount").value(100))
        .andExpect(jsonPath("$.data.channels[2].channel").value("手工补录"))
        .andExpect(jsonPath("$.data.channels[2].batchCount").value(4))
        .andExpect(jsonPath("$.data.formalRecordCount").value(100))
        .andExpect(jsonPath("$.data.softwareJobCount").value(62))
        .andExpect(jsonPath("$.data.qualityScorePercent").value(62.0))
        .andExpect(jsonPath("$.data.recentImports.length()").value(1))
        .andExpect(jsonPath("$.data.recentImports[0].fileName").value("jobs.xlsx"))
        .andExpect(jsonPath("$.data.qualityReportDownloadUrl")
            .value("/api/v1/data/reports/data-quality"))
        .andExpect(jsonPath("$.data.externalSources").doesNotExist())
        .andExpect(jsonPath("$.data.coveragePercent").doesNotExist());
  }
}
