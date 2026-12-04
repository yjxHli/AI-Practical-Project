package com.xjy.data.controller;

import com.xjy.data.model.TraceabilityVO;
import com.xjy.data.service.TraceabilityService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据溯源核对接口：仅转发，缺失字段的“未提供”口径在 Service。
 * Implements: spec.md#REQ-03、REQ-75、AC-95；plan.md#3.2 数据溯源。
 */
@RestController
@RequestMapping("/api/v1/data/records")
public class TraceabilityController {

    private final TraceabilityService traceabilityService;

    public TraceabilityController(TraceabilityService traceabilityService) {
        this.traceabilityService = traceabilityService;
    }

    @GetMapping("/{id}/traceability")
    public Result<TraceabilityVO> traceability(@PathVariable long id) {
        return Result.success(traceabilityService.find(id));
    }
}
