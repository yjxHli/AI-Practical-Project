package com.xjy.data.service;

import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.ReportCmd;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReportVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T242：报告编制测试（AC-32）。
 * RPT-* 编号生成规则、模板生成与上传归档、本地磁盘文件存储、版本与状态口径。
 * Implements: spec.md#REQ-26、AC-32；plan.md#3.2 `/api/v1/reports`。
 */
@DisplayName("ReportService 报告编制（AC-32）")
class ReportServiceTest {

    private ReportMapper reportMapper;
    private ReportService service;

    @TempDir
    Path tempDir;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        service = new ReportService(reportMapper, new ReportFileStorage(tempDir.toString()));
    }

    @Test
    @DisplayName("AC-32 模板生成：RPT-日期-当日序号、默认评审中、正文快照落本地磁盘")
    void ac32_createByTemplate() throws Exception {
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(2L);

        ReportVO vo = service.create(new ReportCmd("2026年度人才需求分析报告", "PDF", "BRIEFING",
                "年度人才需求与技能热度分析", "2026年度", 12, "TEMPLATE", "ANNUAL", 2026,
                null, null));

        String today = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyyMMdd"));
        assertThat(vo.reportCode()).isEqualTo("RPT-" + today + "-003");
        assertThat(vo.status()).isEqualTo("REVIEWING");
        assertThat(vo.statusLabel()).isEqualTo("评审中");
        assertThat(vo.versionTag()).isEqualTo("BRIEFING");
        assertThat(vo.versionLabel()).isEqualTo("汇报版");
        assertThat(vo.coverPeriod()).isEqualTo("2026年度");
        assertThat(vo.pageCount()).isEqualTo(12);

        ArgumentCaptor<ReportEntity> captor = ArgumentCaptor.forClass(ReportEntity.class);
        verify(reportMapper).insert(captor.capture());
        ReportEntity saved = captor.getValue();
        assertThat(saved.getReportCode()).isEqualTo(vo.reportCode());
        assertThat(saved.getReportStatus()).isEqualTo("REVIEWING");
        assertThat(saved.getObjectKey())
                .isEqualTo("reports/" + vo.reportCode() + "/" + vo.reportCode() + ".txt");
        assertThat(saved.getFileSize()).isPositive();

        Path generated = tempDir.resolve(saved.getObjectKey());
        assertThat(generated).exists();
        assertThat(Files.readString(generated, StandardCharsets.UTF_8))
                .contains("2026年度人才需求分析报告")
                .contains("2026年度")
                .contains("汇报版");
    }

    @Test
    @DisplayName("AC-32 上传归档：附件内容原样落盘、大小与格式一致、版本为脱敏公开版")
    void ac32_createByUpload() throws Exception {
        byte[] content = "季度岗位与技能热度分析报告正文".getBytes(StandardCharsets.UTF_8);
        String base64 = Base64.getEncoder().encodeToString(content);
        when(reportMapper.countByCodePrefix(anyString())).thenReturn(0L);

        ReportVO vo = service.create(new ReportCmd("季度岗位与技能热度分析报告", "EXCEL", "PUBLIC",
                "季度分析", "2026Q3", 8, "UPLOAD", null, null,
                "季度报告.xlsx", base64));

        assertThat(vo.versionLabel()).isEqualTo("脱敏公开版");
        assertThat(vo.fileSize()).isEqualTo((long) content.length);

        ArgumentCaptor<ReportEntity> captor = ArgumentCaptor.forClass(ReportEntity.class);
        verify(reportMapper).insert(captor.capture());
        Path stored = tempDir.resolve(captor.getValue().getObjectKey());
        assertThat(stored).exists();
        assertThat(Files.readAllBytes(stored)).isEqualTo(content);
        assertThat(captor.getValue().getObjectKey()).endsWith("季度报告.xlsx");
    }

    @Test
    @DisplayName("AC-32 编制参数非法：缺名称/格式或版本或来源不支持/上传缺文件均显式 400 且不入库")
    void ac32_invalidCommandRejected() {
        assertThatThrownBy(() -> service.create(new ReportCmd(" ", "PDF", "BRIEFING", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "WORD", "BRIEFING", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "OTHER", null, null,
                null, "TEMPLATE", "ANNUAL", 2026, null, null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "BRIEFING", null, null,
                null, "UPLOAD", null, null, "报告.pdf", null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-32 上传内容 Base64 非法：显式 400，不生成报告")
    void ac32_invalidBase64Rejected() {
        assertThatThrownBy(() -> service.create(new ReportCmd("报告", "PDF", "BRIEFING", null, null,
                null, "UPLOAD", null, null, "报告.pdf", "!!!not-base64!!!")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-32 报告列表：状态筛选下传、id 倒序、统计总数")
    void ac32_listReports() {
        ReportEntity row = new ReportEntity();
        row.setId(7L);
        row.setReportCode("RPT-20261130-001");
        row.setReportName("年度报告");
        row.setFormat("PDF");
        row.setReportStatus("PUBLISHED");
        row.setVersionTag("BRIEFING");
        when(reportMapper.list("PUBLISHED")).thenReturn(List.of(row));

        PageVO<ReportVO> page = service.list("published");

        verify(reportMapper).list("PUBLISHED");
        assertThat(page.total()).isEqualTo(1);
        assertThat(page.records()).hasSize(1);
        assertThat(page.records().get(0).statusLabel()).isEqualTo("已发布");
    }

    @Test
    @DisplayName("AC-60 未指定状态（null/空白）：返回全部报告，不触发 400")
    void ac60_listWithoutStatus() {
        when(reportMapper.list(null)).thenReturn(List.of());

        assertThat(service.list(null).total()).isZero();
        assertThat(service.list("  ").total()).isZero();

        verify(reportMapper, org.mockito.Mockito.times(2)).list(null);
    }

    @Test
    @DisplayName("AC-32 列表状态非法：显式 400")
    void ac32_listInvalidStatusRejected() {
        assertThatThrownBy(() -> service.list("DONE"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).list(any());
    }
}
