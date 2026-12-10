package com.xjy.data.controller;

import com.xjy.context.UserContext;
import com.xjy.data.model.AdjustmentWindowStartCommand;
import com.xjy.data.model.ReviewCommand;
import com.xjy.data.model.WindowVO;
import com.xjy.data.service.AdjustmentWindowService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调整窗口与四级评审：查询真实进度、当前阶段通过/驳回。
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

    /** 当前评审阶段通过/驳回（仅「建议审阅确认」权限点；驳回须填写意见）。 */
    @PostMapping("/adjustment-window/review")
    public Result<WindowVO> review(@RequestBody ReviewCommand command) {
        return Result.success(adjustmentWindowService.review(command, UserContext.current()));
    }

    /** 重新发起调整建议评审（清空审批记录，首个阶段置为进行中）。 */
    @PostMapping("/adjustment-window/restart")
    public Result<WindowVO> restart() {
        return Result.success(adjustmentWindowService.restart(UserContext.current()));
    }

    /** 发起新的评审主题：新建窗口并继承阶段模板。 */
    @PostMapping("/adjustment-window/start")
    public Result<WindowVO> start(@RequestBody AdjustmentWindowStartCommand command) {
        return Result.success(adjustmentWindowService.start(command, UserContext.current()));
    }
}
