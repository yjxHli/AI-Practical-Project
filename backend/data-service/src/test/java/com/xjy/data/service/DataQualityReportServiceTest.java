package com.xjy.data.service;

import com.xjy.data.mapper.DataQualityReportMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 数据质量报告生成：落本地磁盘文件存储，内容含 REQ-06 质量指标口径说明。
 * Implements: spec.md#REQ-36、AC-38、REQ-06；plan.md#3.2。
 */
class DataQualityReportServiceTest {

    private static final Clock FIXED_CLOCK = Clock.fixed(
            Instant.parse("2026-11-29T07:30:00Z"), ZoneId.of("Asia/Shanghai"));

    private final DataQualityReportMapper mapper = mock(DataQualityReportMapper.class);

    @TempDir
    Path reportDir;

    @Test
    @DisplayName("AC-38 报告内容含数据质量评分与 REQ-06 四项质量指标口径说明，并落盘可下载")
    void ac38_reportContainsQualityScoreAndReq06MetricDefinitions() throws Exception {
        when(mapper.countFormalRecords()).thenReturn(10L);
        when(mapper.countSoftwareJobs()).thenReturn(7L);
        DataQualityReportService service = new DataQualityReportService(mapper, FIXED_CLOCK,
                reportDir.toString());

        DataQualityReportService.ReportFile report = service.generate();

        assertThat(report.path()).exists();
        assertThat(Files.readAllBytes(report.path())).isEqualTo(report.content());
        String content = new String(report.content(), StandardCharsets.UTF_8);
        assertThat(content)
                .contains("数据质量评分", "70.0%", "正式表全部记录数", "保留 1 位小数")
                .contains("必填字段完整率", "重复职位识别数量", "异常薪资范围数量",
                        "技能标签归一化完整度", "标注进行中");
        assertThat(report.fileName()).startsWith("data-quality-report-").endsWith(".csv");
    }

    @Test
    @DisplayName("AC-38 报告文件名含时间戳且不覆盖历史（重复生成保留多份）")
    void ac38_repeatedGeneration_keepsHistory() {
        when(mapper.countFormalRecords()).thenReturn(10L);
        when(mapper.countSoftwareJobs()).thenReturn(7L);
        DataQualityReportService service = new DataQualityReportService(mapper, FIXED_CLOCK,
                reportDir.toString());

        DataQualityReportService.ReportFile first = service.generate();
        DataQualityReportService.ReportFile second = service.generate();

        assertThat(first.fileName()).isNotEqualTo(second.fileName());
        assertThat(first.path()).exists();
        assertThat(second.path()).exists();
    }
}
