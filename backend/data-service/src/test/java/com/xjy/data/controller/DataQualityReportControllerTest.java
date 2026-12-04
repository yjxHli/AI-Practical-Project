package com.xjy.data.controller;

import com.xjy.data.service.DataQualityReportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 数据质量报告下载契约测试（C-06 数据质量报告，文件流）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 /api/v1/data/reports/data-quality。
 */
class DataQualityReportControllerTest {

    private DataQualityReportService dataQualityReportService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        dataQualityReportService = mock(DataQualityReportService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new DataQualityReportController(dataQualityReportService))
                .build();
    }

    @Test
    @DisplayName("AC-38 点击下载数据质量报告后报告可获得（文件流 + 附件文件名）")
    void ac38_downloadDataQualityReport_returnsFileStream() throws Exception {
        byte[] content = ("指标,数值,口径说明\n"
                + "数据质量评分,70.0%,软件相关岗位数 ÷ 正式表全部记录数 × 100%\n")
                .getBytes(StandardCharsets.UTF_8);
        when(dataQualityReportService.generate())
                .thenReturn(new DataQualityReportService.ReportFile(
                        "data-quality-report-1.csv", Path.of("data-quality-report-1.csv"), content));

        mockMvc.perform(get("/api/v1/data/reports/data-quality"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        containsString("attachment; filename=\"data-quality-report-1.csv\"")))
                .andExpect(content().contentTypeCompatibleWith("text/csv"))
                .andExpect(content().bytes(content));

        verify(dataQualityReportService).generate();
    }
}
