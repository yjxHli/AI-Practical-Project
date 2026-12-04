package com.xjy.data.controller;

import com.xjy.data.model.ManualRecordCommand;
import com.xjy.data.model.RecordVO;
import com.xjy.data.service.ManualRecordService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 手工补录接口：仅转发，业务规则在 Service。
 * Implements: spec.md#REQ-75、AC-93、AC-95；plan.md#3.2 /api/v1/records/manual。
 */
@RestController
@RequestMapping("/api/v1/records")
public class ManualRecordController {

    private final ManualRecordService manualRecordService;

    public ManualRecordController(ManualRecordService manualRecordService) {
        this.manualRecordService = manualRecordService;
    }

    @PostMapping("/manual")
    public Result<RecordVO> create(@RequestBody ManualRecordCommand command) {
        return Result.success(manualRecordService.create(command));
    }
}
