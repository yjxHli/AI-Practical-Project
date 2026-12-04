package com.xjy.data.controller;

import com.xjy.data.model.DashboardExportCmd;
import com.xjy.data.model.ExportFile;
import com.xjy.data.service.DashboardExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 看板统计报告导出（按当前筛选条件，PDF/Excel 文件流）。
 * Implements: spec.md#REQ-73、AC-90；plan.md#3.2 `/api/v1/dashboard/export`。
 */
@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardExportController {

    private final DashboardExportService dashboardExportService;

    public DashboardExportController(DashboardExportService dashboardExportService) {
        this.dashboardExportService = dashboardExportService;
    }

    @PostMapping("/export")
    public ResponseEntity<byte[]> export(@RequestBody DashboardExportCmd cmd) {
        ExportFile file = dashboardExportService.export(cmd);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}
