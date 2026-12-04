package com.xjy.data.controller;

import com.xjy.data.model.ImportOverviewVO;
import com.xjy.data.model.ImportTaskListItemVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.service.ImportOverviewService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 导入概览与任务管理接口：概览统计、任务列表与搜索。
 * Implements: spec.md#REQ-55、AC-58、AC-83；plan.md#3.2 /api/v1/imports/overview、/api/v1/imports/tasks。
 */
@RestController
@RequestMapping("/api/v1/imports")
public class ImportOverviewController {

    private final ImportOverviewService importOverviewService;

    public ImportOverviewController(ImportOverviewService importOverviewService) {
        this.importOverviewService = importOverviewService;
    }

    @GetMapping("/overview")
    public Result<ImportOverviewVO> overview() {
        return Result.success(importOverviewService.overview());
    }

    @GetMapping("/tasks")
    public Result<PageVO<ImportTaskListItemVO>> tasks(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(importOverviewService.tasks(keyword, status, page, pageSize));
    }
}
