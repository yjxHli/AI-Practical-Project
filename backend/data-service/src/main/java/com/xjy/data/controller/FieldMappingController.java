package com.xjy.data.controller;

import com.xjy.data.model.MappingViewVO;
import com.xjy.data.service.MappingViewService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字段映射视图与自动匹配接口。
 * Implements: spec.md#REQ-04、AC-05、AC-78；plan.md#3.2 /imports/tasks/{id}/mapping[/automatch]。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class FieldMappingController {

    private final MappingViewService mappingViewService;

    public FieldMappingController(MappingViewService mappingViewService) {
        this.mappingViewService = mappingViewService;
    }

    @GetMapping("/{id}/mapping")
    public Result<MappingViewVO> view(@PathVariable long id) {
        return Result.success(mappingViewService.view(id));
    }

    @PostMapping("/{id}/mapping/automatch")
    public Result<MappingViewVO> automatch(@PathVariable long id) {
        return Result.success(mappingViewService.automatch(id));
    }
}
