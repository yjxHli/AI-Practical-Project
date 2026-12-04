package com.xjy.data.service;

import com.xjy.data.mapper.JobRecordMapper;
import com.xjy.data.model.TraceabilityVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T294：溯源字段与查询测试（AC-95）。
 * 依据：spec.md#REQ-03、REQ-75、AC-95；db-design.md#TABLE-16（source_channel/collected_at/source_url）。
 */
class TraceabilityServiceTest {

    private static final String NOT_PROVIDED = "未提供";

    private final JobRecordMapper jobRecordMapper = mock(JobRecordMapper.class);
    private TraceabilityService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        service = new TraceabilityService(jobRecordMapper);
    }

    @Test
    @DisplayName("AC-95 溯源核对：按记录查询返回来源渠道/采集导入时间/原始链接三要素")
    void ac95_queryTraceabilityReturnsThreeElements() {
        when(jobRecordMapper.findTraceability(7L)).thenReturn(new JobRecordMapper.TraceabilityRow(
                7L, "BOSS直聘", LocalDateTime.of(2026, 11, 28, 10, 30),
                "https://www.zhipin.com/job_detail/abc.html"));

        TraceabilityVO traceability = service.find(7L);

        assertThat(traceability.recordId()).isEqualTo(7L);
        assertThat(traceability.sourceChannel()).isEqualTo("BOSS直聘");
        assertThat(traceability.collectedAt()).isEqualTo("2026-11-28 10:30:00");
        assertThat(traceability.sourceUrl()).isEqualTo("https://www.zhipin.com/job_detail/abc.html");
    }

    @Test
    @DisplayName("AC-95 历史数据缺失溯源字段：显式展示“未提供”，不伪造来源")
    void ac95_missingTraceabilityFieldsShownAsNotProvided() {
        when(jobRecordMapper.findTraceability(8L))
                .thenReturn(new JobRecordMapper.TraceabilityRow(8L, null, null, null));

        TraceabilityVO traceability = service.find(8L);

        assertThat(traceability.sourceChannel()).isEqualTo(NOT_PROVIDED);
        assertThat(traceability.collectedAt()).isEqualTo(NOT_PROVIDED);
        assertThat(traceability.sourceUrl()).isEqualTo(NOT_PROVIDED);
    }

    @Test
    @DisplayName("AC-95 空白溯源字段同样按“未提供”展示")
    void ac95_blankTraceabilityFieldsShownAsNotProvided() {
        when(jobRecordMapper.findTraceability(9L))
                .thenReturn(new JobRecordMapper.TraceabilityRow(9L, " ", null, ""));

        TraceabilityVO traceability = service.find(9L);

        assertThat(traceability.sourceChannel()).isEqualTo(NOT_PROVIDED);
        assertThat(traceability.sourceUrl()).isEqualTo(NOT_PROVIDED);
    }

    @Test
    @DisplayName("AC-95 记录不存在：溯源查询显式 404")
    void ac95_recordNotFound() {
        when(jobRecordMapper.findTraceability(404L)).thenReturn(null);

        assertThatThrownBy(() -> service.find(404L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("AC-95 导入映射支持原始链接列：解析后保留 sourceUrl 原文")
    void ac95_importFileSupportsSourceUrlColumn() throws IOException {
        Path file = tempDir.resolve("jobs.csv");
        Files.writeString(file, "公司名称,岗位名称,工作地点,发布日期,原始链接\n"
                + "南京星辰科技有限公司,Java 开发工程师,南京,2026-11-20,https://example.com/job/1\n",
                StandardCharsets.UTF_8);
        List<ImportFileParser.ParsedRow> rows = new ArrayList<>();

        new ImportFileParser().parse(file, "jobs.csv", rows::add);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).payload()).containsEntry("sourceUrl", "https://example.com/job/1");
        assertThat(ImportFileParser.standardFieldDictionary()).hasSize(33);
    }
}
