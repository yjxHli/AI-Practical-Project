package com.xjy.data.controller;

import com.xjy.data.model.ImportResultVO;
import com.xjy.data.service.ImportResultService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 导入结果面板接口。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.2 /imports/tasks/{id}/result、ImportResultVO。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class ImportResultController {

    private final ImportResultService importResultService;

    public ImportResultController(ImportResultService importResultService) {
        this.importResultService = importResultService;
    }

    @GetMapping("/{id}/result")
    public Result<ImportResultVO> result(@PathVariable long id,
                                         @RequestParam(defaultValue = "1") int page,
                                         @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(importResultService.result(id, page, pageSize));
    }
}
