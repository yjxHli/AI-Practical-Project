package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.context.UserContext;
import com.xjy.user.model.ApprovalReviewCommand;
import com.xjy.user.model.ApprovalSubmitCommand;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.ApprovalVO;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.service.ApprovalService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 关键操作复核接口（复核点权限；复核人≠提交人由 Service 强校验）。
 * Implements: plan.md#3.2 /api/v1/admin/approvals；spec.md#REQ-74、AC-92。
 */
@RestController
@RequestMapping("/api/v1/admin/approvals")
public class ApprovalController {

    private final ApprovalService approvalService;
    private final PermissionChecker permissionChecker;

    public ApprovalController(ApprovalService approvalService, PermissionChecker permissionChecker) {
        this.approvalService = approvalService;
        this.permissionChecker = permissionChecker;
    }

    @GetMapping
    public Result<Page<ApprovalVO>> list(@RequestParam(required = false) String status,
                                         @RequestParam(defaultValue = "1") long page,
                                         @RequestParam(defaultValue = "10") long size) {
        permissionChecker.require(PermissionPoint.KEY_OPERATION_APPROVAL);
        return Result.success(approvalService.list(status, page, size));
    }

    @PostMapping
    public Result<ApprovalSubmittedVO> submit(@RequestBody ApprovalSubmitCommand command) {
        permissionChecker.require(PermissionPoint.KEY_OPERATION_APPROVAL);
        permissionChecker.requireWritable();
        return Result.success(approvalService.submit(command, currentUserId()));
    }

    @PostMapping("/{id}/approve")
    public Result<Void> approve(@PathVariable long id,
                                @RequestBody(required = false) ApprovalReviewCommand command) {
        permissionChecker.require(PermissionPoint.KEY_OPERATION_APPROVAL);
        permissionChecker.requireWritable();
        approvalService.approve(id, commentOf(command), currentUserId());
        return Result.success(null);
    }

    @PostMapping("/{id}/reject")
    public Result<Void> reject(@PathVariable long id,
                               @RequestBody(required = false) ApprovalReviewCommand command) {
        permissionChecker.require(PermissionPoint.KEY_OPERATION_APPROVAL);
        permissionChecker.requireWritable();
        approvalService.reject(id, commentOf(command), currentUserId());
        return Result.success(null);
    }

    private static String commentOf(ApprovalReviewCommand command) {
        return command == null ? null : command.comment();
    }

    private static long currentUserId() {
        UserContext.CurrentUser current = UserContext.current();
        if (current == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        return current.userId();
    }
}
