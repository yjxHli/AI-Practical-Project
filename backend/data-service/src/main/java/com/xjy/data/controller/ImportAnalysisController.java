package com.xjy.data.controller;

import com.xjy.data.model.ImportAnalysisPreviewVO;
import com.xjy.data.service.ImportAnalysisService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 导入自动分析接口（步骤4）：GET 只读预览阶段与库内统计；POST 显式触发 AI 基于本批次上传内容分析。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.2 `/imports/tasks/{id}/analysis`。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class ImportAnalysisController {

    private final ImportAnalysisService importAnalysisService;

    public ImportAnalysisController(ImportAnalysisService importAnalysisService) {
        this.importAnalysisService = importAnalysisService;
    }

    @GetMapping("/{id}/analysis")
    public Result<ImportAnalysisPreviewVO> analysis(@PathVariable long id) {
        return Result.success(importAnalysisService.preview(id));
    }

    @PostMapping("/{id}/analysis")
    public Result<ImportAnalysisPreviewVO> analyze(@PathVariable long id) {
        return Result.success(importAnalysisService.analyze(id));
    }
}
