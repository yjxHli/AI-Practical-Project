package com.xjy.data.controller;

import com.xjy.data.model.WindowVO;
import com.xjy.data.service.AdjustmentWindowService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调整窗口与多级评审进度（展示性，无审批动作）。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class AdjustmentWindowController {

    private final AdjustmentWindowService adjustmentWindowService;

    public AdjustmentWindowController(AdjustmentWindowService adjustmentWindowService) {
        this.adjustmentWindowService = adjustmentWindowService;
    }

    @GetMapping("/adjustment-window")
    public Result<WindowVO> window() {
        return Result.success(adjustmentWindowService.window());
    }
}
