package com.xjy.data.controller;

import com.xjy.data.model.ExportFile;
import com.xjy.data.model.SuggestionExportCmd;
import com.xjy.data.service.SuggestionExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业调整建议报告导出（PDF/Excel 文件流）。
 * Implements: spec.md#REQ-73、AC-91；plan.md#3.2 `/api/v1/suggestions/export`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionExportController {

    private final SuggestionExportService suggestionExportService;

    public SuggestionExportController(SuggestionExportService suggestionExportService) {
        this.suggestionExportService = suggestionExportService;
    }

    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@RequestBody SuggestionExportCmd cmd) {
        ExportFile file = suggestionExportService.export(cmd);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}
