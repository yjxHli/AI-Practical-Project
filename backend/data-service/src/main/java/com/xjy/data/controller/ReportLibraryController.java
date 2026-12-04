package com.xjy.data.controller;

import com.xjy.data.model.ReportDetailVO;
import com.xjy.data.model.ReportStatusCmd;
import com.xjy.data.service.ReportDetailService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 报告库在线阅读与状态流转。
 * Implements: spec.md#REQ-58、AC-60；plan.md#3.2 `/api/v1/reports/{id}`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportLibraryController {

    private final ReportDetailService reportDetailService;

    public ReportLibraryController(ReportDetailService reportDetailService) {
        this.reportDetailService = reportDetailService;
    }

    @GetMapping("/{id}")
    public Result<ReportDetailVO> detail(@PathVariable long id) {
        return Result.success(reportDetailService.detail(id));
    }

    @PutMapping("/{id}/status")
    public Result<Void> updateStatus(@PathVariable long id, @RequestBody ReportStatusCmd cmd) {
        reportDetailService.updateStatus(id, cmd == null ? null : cmd.status());
        return Result.success(null);
    }
}
