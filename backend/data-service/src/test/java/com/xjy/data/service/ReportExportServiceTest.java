package com.xjy.data.service;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.ReportEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T266：年度/分析报告导出测试（AC-89）。
 * 报告库指定报告导出 PDF/Excel，文件可打开、内容与报告正文/指标一致，Word 显式拒绝。
 * Implements: spec.md#REQ-73、AC-89；plan.md#3.2 `/api/v1/reports/{id}/export`。
 */
@DisplayName("ReportExportService 年度/分析报告导出（AC-89）")
class ReportExportServiceTest {

    private ReportMapper reportMapper;
    private ReportExportService service;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        service = new ReportExportService(reportMapper, new ExportRenderer());
    }

    private static ReportEntity report() {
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
        entity.setCreatedAt(LocalDateTime.of(2026, 11, 30, 9, 0));
        return entity;
    }

    @Test
    @DisplayName("AC-89 导出 PDF：文件可打开，正文含报告名称与摘要，Word 格式不提供")
    void ac89_exportPdf() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(report());

        ExportFile file = service.export(1L, "pdf");

        assertThat(file.fileName()).isEqualTo("RPT-20261130-001.pdf");
        assertThat(file.contentType()).isEqualTo(ExportRenderer.PDF_CONTENT_TYPE);
        assertThat(new String(file.content(), 0, 5, StandardCharsets.ISO_8859_1)).isEqualTo("%PDF-");
        PdfReader reader = new PdfReader(file.content());
        assertThat(reader.getNumberOfPages()).isEqualTo(1);
        String text = new PdfTextExtractor(reader).getTextFromPage(1);
        assertThat(text).contains("2026年度人才需求分析报告")
                .contains("年度人才需求与技能热度分析")
                .contains("12");
        reader.close();
    }

    @Test
    @DisplayName("AC-89 导出 Excel：文件可打开，指标与报告正文一致")
    void ac89_exportExcel() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(report());

        ExportFile file = service.export(1L, "excel");

        assertThat(file.fileName()).isEqualTo("RPT-20261130-001.xlsx");
        assertThat(file.contentType()).isEqualTo(ExportRenderer.EXCEL_CONTENT_TYPE);
        Map<String, String> cells = new HashMap<>();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file.content()))) {
            Sheet sheet = workbook.getSheet("年度分析报告");
            assertThat(sheet).isNotNull();
            for (Row row : sheet) {
                if (row.getRowNum() > 0) {
                    cells.put(row.getCell(0).getStringCellValue(),
                            row.getCell(1).getStringCellValue());
                }
            }
        }
        assertThat(cells).containsEntry("报告编号", "RPT-20261130-001")
                .containsEntry("页数", "12")
                .containsEntry("摘要", "年度人才需求与技能热度分析");
    }

    @Test
    @DisplayName("AC-89 Word 格式请求显式拒绝（400），只支持 PDF/Excel")
    void ac89_wordRejected() {
        assertThatThrownBy(() -> service.export(1L, "word"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.export(1L, "docx"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    @DisplayName("AC-89 报告不存在：导出显式 404")
    void ac89_missingReport() {
        when(reportMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.export(9L, "pdf"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
