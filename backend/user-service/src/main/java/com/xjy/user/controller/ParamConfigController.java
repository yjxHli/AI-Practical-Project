package com.xjy.user.controller;

import com.xjy.context.UserContext;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.ParamUpdateCommand;
import com.xjy.user.model.ParamVO;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.service.ApprovalService;
import com.xjy.user.service.ParamConfigService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 参数配置接口（参数配置权限点）：列表读 Nacos；变更先提交复核单，复核通过后由复核编排发布 Nacos。
 * Implements: plan.md#3.2 /api/v1/admin/params；spec.md#REQ-63、REQ-74、AC-75、AC-92；AD-17。
 */
@RestController
@RequestMapping("/api/v1/admin/params")
public class ParamConfigController {

    private final ParamConfigService paramConfigService;
    private final ApprovalService approvalService;
    private final PermissionChecker permissionChecker;

    public ParamConfigController(ParamConfigService paramConfigService,
                                 ApprovalService approvalService,
                                 PermissionChecker permissionChecker) {
        this.paramConfigService = paramConfigService;
        this.approvalService = approvalService;
        this.permissionChecker = permissionChecker;
    }

    @GetMapping
    public Result<List<ParamVO>> list() {
        permissionChecker.require(PermissionPoint.PARAM_CONFIG);
        return Result.success(paramConfigService.list());
    }

    @PutMapping("/{key}")
    public Result<ApprovalSubmittedVO> update(@PathVariable String key,
                                              @RequestBody ParamUpdateCommand command) {
        permissionChecker.require(PermissionPoint.PARAM_CONFIG);
        permissionChecker.requireWritable();
        Map<String, Object> payload = paramConfigService.updatePayload(key,
                command == null ? null : command.value(),
                command == null ? null : command.description());
        return Result.success(approvalService.submit(ApprovalOperationType.PARAM_CONFIG, payload,
                currentUserId()));
    }

    private static long currentUserId() {
        UserContext.CurrentUser current = UserContext.current();
        if (current == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        return current.userId();
    }
}
