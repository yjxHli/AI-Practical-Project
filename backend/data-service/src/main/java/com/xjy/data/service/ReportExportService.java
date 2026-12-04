package com.xjy.data.service;

import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ExportFile;
import com.xjy.data.model.ReportEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 年度/分析报告导出：PDF（OpenPDF）与 Excel（EasyExcel）文件流，内容与报告正文/指标一致。
 * Word 格式显式拒绝；生成失败显式报错（INV-07）。
 * Implements: spec.md#REQ-73、AC-89；plan.md#3.2 `/api/v1/reports/{id}/export`。
 */
@Service
public class ReportExportService {

    private static final Map<String, String> STATUS_LABELS = Map.of(
            "PUBLISHED", "已发布", "REVIEWING", "评审中", "ARCHIVED", "已存档");
    private static final Map<String, String> VERSION_LABELS = Map.of(
            "BRIEFING", "汇报版", "PUBLIC", "脱敏公开版");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final ReportMapper reportMapper;
    private final ExportRenderer exportRenderer;

    public ReportExportService(ReportMapper reportMapper, ExportRenderer exportRenderer) {
        this.reportMapper = reportMapper;
        this.exportRenderer = exportRenderer;
    }

    public ExportFile export(long id, String format) {
        String target = normalizeFormat(format);
        ReportEntity report = reportMapper.findById(id);
        if (report == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "报告不存在: " + id);
        }
        String title = report.getReportName();
        List<String[]> entries = entries(report);

        if ("PDF".equals(target)) {
            List<String> lines = entries.stream()
                    .map(entry -> entry[0] + "：" + entry[1])
                    .toList();
            return new ExportFile(report.getReportCode() + ".pdf", ExportRenderer.PDF_CONTENT_TYPE,
                    exportRenderer.pdf(title, lines));
        }
        List<String> headers = List.of("字段", "内容");
        List<List<String>> rows = entries.stream()
                .map(entry -> List.of(entry[0], entry[1]))
                .toList();
        return new ExportFile(report.getReportCode() + ".xlsx", ExportRenderer.EXCEL_CONTENT_TYPE,
                exportRenderer.excel("年度分析报告", headers, rows));
    }

    private static List<String[]> entries(ReportEntity report) {
        List<String[]> entries = new ArrayList<>();
        entries.add(new String[]{"报告编号", report.getReportCode()});
        entries.add(new String[]{"报告名称", report.getReportName()});
        entries.add(new String[]{"报告格式", report.getFormat()});
        entries.add(new String[]{"版本", label(VERSION_LABELS, report.getVersionTag())});
        entries.add(new String[]{"覆盖周期", textOrNone(report.getCoverPeriod())});
        entries.add(new String[]{"页数", report.getPageCount() == null
                ? "无数据" : String.valueOf(report.getPageCount())});
        entries.add(new String[]{"评审阶段", label(STATUS_LABELS, report.getReportStatus())});
        entries.add(new String[]{"生成时间", report.getCreatedAt() == null
                ? "无数据" : report.getCreatedAt().format(TIMESTAMP)});
        entries.add(new String[]{"摘要", textOrNone(report.getSummary())});
        return entries;
    }

    /** 仅支持 PDF/Excel；Word 及其他格式显式 400。 */
    private static String normalizeFormat(String format) {
        if (format == null || format.isBlank()) {
            return "PDF";
        }
        String normalized = format.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "PDF" -> "PDF";
            case "EXCEL", "XLSX", "XLS" -> "EXCEL";
            default -> throw new ApiException(ErrorCode.PARAM_INVALID,
                    "仅支持 PDF/Excel 导出，不支持该格式: " + format);
        };
    }

    private static String label(Map<String, String> labels, String code) {
        if (code == null) {
            return "无数据";
        }
        return labels.getOrDefault(code, code);
    }

    private static String textOrNone(String value) {
        return value == null || value.isBlank() ? "无" : value;
    }
}
