package com.xjy.data.controller;

import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.MappingConfirmCommand;
import com.xjy.data.service.ImportValidateService;
import com.xjy.data.service.MappingConfirmService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 映射保存、开始数据校验与放弃任务接口（仅转发，不含业务规则）。
 * Implements: spec.md#REQ-04、REQ-05、AC-05、UH-02；plan.md#3.2 PUT /mapping、POST /validate、DELETE /tasks/{id}。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class MappingConfirmController {

    private final MappingConfirmService mappingConfirmService;
    private final ImportValidateService importValidateService;

    public MappingConfirmController(MappingConfirmService mappingConfirmService,
                                    ImportValidateService importValidateService) {
        this.mappingConfirmService = mappingConfirmService;
        this.importValidateService = importValidateService;
    }

    @PutMapping("/{id}/mapping")
    public Result<ImportTaskVO> confirm(@PathVariable long id,
                                        @RequestBody MappingConfirmCommand command) {
        return Result.success(mappingConfirmService.confirm(id, command));
    }

    /** 开始数据校验：显式触发校验入库（保存映射不再自动校验）。 */
    @PostMapping("/{id}/validate")
    public Result<ImportValidateService.ValidationStats> validate(@PathVariable long id) {
        return Result.success(importValidateService.validate(id));
    }

    @DeleteMapping("/{id}")
    public Result<Void> discard(@PathVariable long id) {
        mappingConfirmService.discard(id);
        return Result.success(null);
    }
}
