package com.xjy.data.controller;

import com.xjy.data.model.AnalysisExportCmd;
import com.xjy.data.model.EngineInfoVO;
import com.xjy.data.service.AnalysisExportService;
import com.xjy.web.Result;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分析导出与分析引擎信息：导出分析集/岗位明细/技能清单为 xlsx，展示模型版本/样本数/运行状态。
 * Implements: spec.md#REQ-45、REQ-46、AC-46；plan.md#3.2 `/api/v1/analysis/exports`、`/engine-info`（v3.39.0）。
 */
@RestController
@RequestMapping("/api/v1/analysis")
public class AnalysisExportController {

    private static final MediaType XLSX =
            MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final AnalysisExportService analysisExportService;

    public AnalysisExportController(AnalysisExportService analysisExportService) {
        this.analysisExportService = analysisExportService;
    }

    @PostMapping("/exports")
    public ResponseEntity<byte[]> export(@RequestBody AnalysisExportCmd command) {
        AnalysisExportService.ExportFile file = analysisExportService.export(command);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(XLSX)
                .body(file.content());
    }

    @GetMapping("/engine-info")
    public Result<EngineInfoVO> engineInfo() {
        return Result.success(analysisExportService.engineInfo());
    }
}
