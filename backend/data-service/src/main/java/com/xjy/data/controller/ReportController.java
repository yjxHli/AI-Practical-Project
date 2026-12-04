package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.ReportCmd;
import com.xjy.data.model.ReportVO;
import com.xjy.data.service.ReportService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报告库与编制：列表、模板生成/上传归档入库。
 * Implements: spec.md#REQ-26、REQ-58、AC-32；plan.md#3.2 `/api/v1/reports`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportController {

    private final ReportService reportService;

    public ReportController(ReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping
    public Result<PageVO<ReportVO>> list(@RequestParam(required = false) String status) {
        return Result.success(reportService.list(status));
    }

    @PostMapping
    public Result<ReportVO> create(@RequestBody ReportCmd cmd) {
        return Result.success(reportService.create(cmd));
    }
}
