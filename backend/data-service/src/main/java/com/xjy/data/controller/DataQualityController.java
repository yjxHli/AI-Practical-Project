package com.xjy.data.controller;

import com.xjy.data.model.DuplicateFlagCommand;
import com.xjy.data.model.RecordUpdateCmd;
import com.xjy.data.service.DataQualityService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据质量管理接口：编辑/删除记录、取消/重新标记重复；仅转发，业务规则在 Service。
 * 维护操作经网关审计拦截（/api/v1/data/records/** → “数据质量维护”）记入操作日志。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 /api/v1/data/records/**。
 */
@RestController
@RequestMapping("/api/v1/data/records")
public class DataQualityController {

    private final DataQualityService dataQualityService;

    public DataQualityController(DataQualityService dataQualityService) {
        this.dataQualityService = dataQualityService;
    }

    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable long id, @RequestBody RecordUpdateCmd command) {
        dataQualityService.update(id, command);
        return Result.success(null);
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable long id) {
        dataQualityService.delete(id);
        return Result.success(null);
    }

    @PutMapping("/{id}/duplicate-flag")
    public Result<Void> duplicateFlag(@PathVariable long id,
                                      @RequestBody(required = false) DuplicateFlagCommand command) {
        dataQualityService.setDuplicate(id, command == null ? null : command.duplicate());
        return Result.success(null);
    }
}
