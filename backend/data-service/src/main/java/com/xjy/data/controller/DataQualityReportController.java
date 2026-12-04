package com.xjy.data.controller;

import com.xjy.data.service.DataQualityReportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 数据质量报告下载：只读生成 CSV 报告并以文件流返回（附件）。
 * Implements: spec.md#REQ-36、AC-38；plan.md#3.2 /api/v1/data/reports/data-quality。
 */
@RestController
@RequestMapping("/api/v1/data/reports")
public class DataQualityReportController {

    private static final MediaType TEXT_CSV_UTF8 =
            new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final DataQualityReportService dataQualityReportService;

    public DataQualityReportController(DataQualityReportService dataQualityReportService) {
        this.dataQualityReportService = dataQualityReportService;
    }

    @GetMapping("/data-quality")
    public ResponseEntity<byte[]> download() {
        DataQualityReportService.ReportFile report = dataQualityReportService.generate();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + report.fileName() + "\"")
                .contentType(TEXT_CSV_UTF8)
                .body(report.content());
    }
}
