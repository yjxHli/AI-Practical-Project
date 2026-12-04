package com.xjy.data.controller;

import com.xjy.data.model.ImportSpecVO;
import com.xjy.data.service.ImportSpecService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 导入规范接口。
 * Implements: spec.md#REQ-70、AC-81（v2.24）；plan.md#3.2 /api/v1/imports/spec。
 */
@RestController
@RequestMapping("/api/v1/imports")
public class ImportSpecController {

    private final ImportSpecService importSpecService;

    public ImportSpecController(ImportSpecService importSpecService) {
        this.importSpecService = importSpecService;
    }

    @GetMapping("/spec")
    public Result<ImportSpecVO> spec() {
        return Result.success(importSpecService.spec());
    }
}
