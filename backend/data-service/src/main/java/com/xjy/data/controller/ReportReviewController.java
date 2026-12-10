package com.xjy.data.controller;

import com.xjy.context.UserContext;
import com.xjy.data.model.ReportReviewCmd;
import com.xjy.data.model.ReviewOpinionCmd;
import com.xjy.data.model.ReviewOpinionVO;
import com.xjy.data.model.ReviewProgressVO;
import com.xjy.data.service.ReportReviewService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 报告评审与发布进度、外部专家意见（只读 + 意见录入）。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-progress|review-opinions`。
 */
@RestController
@RequestMapping("/api/v1/reports")
public class ReportReviewController {

    private final ReportReviewService reportReviewService;

    public ReportReviewController(ReportReviewService reportReviewService) {
        this.reportReviewService = reportReviewService;
    }

    @GetMapping("/{id}/review-progress")
    public Result<ReviewProgressVO> progress(@PathVariable long id) {
        return Result.success(reportReviewService.progress(id));
    }

    @GetMapping("/{id}/review-opinions")
    public Result<List<ReviewOpinionVO>> opinions(@PathVariable long id) {
        return Result.success(reportReviewService.opinions(id));
    }

    /** 当前评审阶段通过/驳回（按阶段校验权限；驳回须填写意见）。 */
    @PostMapping("/{id}/review")
    public Result<ReviewProgressVO> review(@PathVariable long id,
                                           @RequestBody ReportReviewCmd cmd) {
        return Result.success(reportReviewService.review(id, cmd, UserContext.current()));
    }

    /** 发起报告评审：为未初始化的历史报告补写四级评审进度（幂等）。 */
    @PostMapping("/{id}/review/initiate")
    public Result<ReviewProgressVO> initiate(@PathVariable long id) {
        return Result.success(reportReviewService.initiate(id, UserContext.current()));
    }

    @PostMapping("/{id}/review-opinions")
    public Result<ReviewOpinionVO> addOpinion(@PathVariable long id,
                                              @RequestBody ReviewOpinionCmd cmd) {
        return Result.success(reportReviewService.addOpinion(id, cmd));
    }
}
