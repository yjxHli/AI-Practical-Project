package com.xjy.ai.controller;

import com.xjy.ai.model.ModelCommand;
import com.xjy.ai.model.ModelStatusCommand;
import com.xjy.ai.model.ModelVO;
import com.xjy.ai.service.ModelAdminService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 模型接入管理接口：列表/新增/修改/启停/删除，回显不含 API Key。
 * Implements: plan.md#3.2 /api/v1/admin/models 系列；spec.md#REQ-67、AC-69。
 */
@RestController
@RequestMapping("/api/v1/admin/models")
public class ModelAdminController {

    private final ModelAdminService modelAdminService;

    public ModelAdminController(ModelAdminService modelAdminService) {
        this.modelAdminService = modelAdminService;
    }

    @GetMapping
    public Result<List<ModelVO>> list() {
        return Result.success(modelAdminService.list());
    }

    @PostMapping
    public Result<ModelVO> create(@RequestBody ModelCommand command) {
        return Result.success(modelAdminService.create(command));
    }

    @PutMapping("/{id}")
    public Result<ModelVO> update(@PathVariable long id, @RequestBody ModelCommand command) {
        return Result.success(modelAdminService.update(id, command));
    }

    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable long id,
                                     @RequestBody ModelStatusCommand command) {
        modelAdminService.changeStatus(id, command == null ? null : command.action());
        return Result.success(null);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable long id) {
        modelAdminService.delete(id);
        return Result.success(null);
    }
}
