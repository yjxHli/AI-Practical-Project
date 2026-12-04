package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.context.UserContext;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountStatusCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.AccountVO;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.PasswordResetCommand;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.service.AccountService;
import com.xjy.user.service.ApprovalService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 账号管理接口（系统管理员权限点；审计员只读拒绝）。
 * 账号创建/停用/密码重置、角色与权限变更为关键操作，先提交复核、复核通过后生效（REQ-74/AC-92）。
 * Implements: plan.md#3.2 /api/v1/admin/accounts 系列；spec.md#REQ-02、REQ-74、AC-65、AC-73、AC-92。
 */
@RestController
@RequestMapping("/api/v1/admin/accounts")
public class AccountController {

    private static final String STATUS_DISABLED = "DISABLED";

    private final AccountService accountService;
    private final ApprovalService approvalService;
    private final PermissionChecker permissionChecker;

    public AccountController(AccountService accountService, ApprovalService approvalService,
                             PermissionChecker permissionChecker) {
        this.accountService = accountService;
        this.approvalService = approvalService;
        this.permissionChecker = permissionChecker;
    }

    @GetMapping
    public Result<Page<AccountVO>> list(@RequestParam(defaultValue = "1") long page,
                                        @RequestParam(defaultValue = "10") long size,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String roleCode,
                                        @RequestParam(required = false) String status) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        return Result.success(accountService.list(page, size, keyword, roleCode, status));
    }

    /** 新增账号立即生效启用（spec.md#REQ-02、AC-65、AC-73：无待审批）。 */
    @PostMapping
    public Result<AccountVO> create(@RequestBody AccountCreateCommand command) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        permissionChecker.requireWritable();
        return Result.success(accountService.create(command));
    }

    /**
     * 维护账号：角色或数据范围变更属关键操作，提交复核；其余字段变更直接生效。
     */
    @PutMapping("/{id}")
    public Result<?> update(@PathVariable long id, @RequestBody AccountUpdateCommand command) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        permissionChecker.requireWritable();
        if (accountService.requiresReview(id, command)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("accountId", id);
            payload.put("name", command.name());
            payload.put("employeeNo", command.employeeNo());
            payload.put("department", command.department());
            payload.put("city", command.city());
            payload.put("roleCode", command.roleCode());
            payload.put("dataScope", command.dataScope());
            payload.put("permissionNote", command.permissionNote());
            return Result.success(approvalService.submit(
                    ApprovalOperationType.ROLE_PERM_CHANGE, payload, currentUserId()));
        }
        return Result.success(accountService.update(id, command));
    }

    /**
     * 启用直接生效；停用属关键操作，提交复核。
     */
    @PutMapping("/{id}/status")
    public Result<ApprovalSubmittedVO> changeStatus(@PathVariable long id,
                                                    @RequestBody AccountStatusCommand command) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        permissionChecker.requireWritable();
        if (STATUS_DISABLED.equals(command.status())) {
            return Result.success(approvalService.submit(
                    ApprovalOperationType.ACCOUNT_DISABLE, Map.of("accountId", id), currentUserId()));
        }
        accountService.changeStatus(id, command.status());
        return Result.success(null);
    }

    @PutMapping("/{id}/password-reset")
    public Result<ApprovalSubmittedVO> resetPassword(@PathVariable long id,
                                                     @RequestBody PasswordResetCommand command) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        permissionChecker.requireWritable();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", id);
        payload.put("newPassword", command.newPassword());
        return Result.success(approvalService.submit(
                ApprovalOperationType.PASSWORD_RESET, payload, currentUserId()));
    }

    @PostMapping("/{id}/force-logout")
    public Result<Void> forceLogout(@PathVariable long id) {
        permissionChecker.require(PermissionPoint.ACCOUNT_MANAGE);
        permissionChecker.requireWritable();
        accountService.forceLogout(id);
        return Result.success(null);
    }

    private static long currentUserId() {
        UserContext.CurrentUser current = UserContext.current();
        if (current == null) {
            throw new ApiException(ErrorCode.UNAUTHORIZED, "缺少登录凭证");
        }
        return current.userId();
    }
}
