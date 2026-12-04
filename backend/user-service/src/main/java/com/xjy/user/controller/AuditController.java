package com.xjy.user.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.xjy.user.model.AuditExportCommand;
import com.xjy.user.model.AuditLogVO;
import com.xjy.user.model.LoginRecordVO;
import com.xjy.user.security.PermissionChecker;
import com.xjy.user.security.PermissionPoint;
import com.xjy.user.service.AuditQueryService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 审计查询与报表导出接口：审计员只读（查看需「审计查看」、导出需「审计导出」）。
 * 系统不提供修改入口；任何编辑/删除尝试显式 403（UH-14）。
 * Implements: spec.md#REQ-24、REQ-25、AC-30；plan.md#3.2 /api/v1/audit/**。
 */
@RestController
@RequestMapping("/api/v1/audit")
public class AuditController {

    private final AuditQueryService auditQueryService;
    private final PermissionChecker permissionChecker;

    public AuditController(AuditQueryService auditQueryService, PermissionChecker permissionChecker) {
        this.auditQueryService = auditQueryService;
        this.permissionChecker = permissionChecker;
    }

    @GetMapping("/logs")
    public Result<Page<AuditLogVO>> logs(@RequestParam(required = false) String keyword,
                                         @RequestParam(defaultValue = "1") long page,
                                         @RequestParam(defaultValue = "10") long size) {
        permissionChecker.require(PermissionPoint.AUDIT_VIEW);
        return Result.success(auditQueryService.operationLogs(keyword, page, size));
    }

    @GetMapping("/login-records")
    public Result<Page<LoginRecordVO>> loginRecords(@RequestParam(required = false) String keyword,
                                                    @RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size) {
        permissionChecker.require(PermissionPoint.AUDIT_VIEW);
        return Result.success(auditQueryService.loginRecords(keyword, page, size));
    }

    @PostMapping("/reports/export")
    public ResponseEntity<byte[]> export(@RequestBody(required = false) AuditExportCommand command) {
        permissionChecker.require(PermissionPoint.AUDIT_EXPORT);
        byte[] content = auditQueryService.export(command);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-report.csv\"")
                .contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .body(content);
    }

    /**
     * 审计日志只读：任何编辑/删除尝试显式拒绝（系统不提供修改入口）。
     */
    @PutMapping("/**")
    public Result<Void> rejectUpdate() {
        throw new ApiException(ErrorCode.FORBIDDEN, "审计日志不可编辑或删除");
    }

    @DeleteMapping("/**")
    public Result<Void> rejectDelete() {
        throw new ApiException(ErrorCode.FORBIDDEN, "审计日志不可编辑或删除");
    }

    @PatchMapping("/**")
    public Result<Void> rejectPatch() {
        throw new ApiException(ErrorCode.FORBIDDEN, "审计日志不可编辑或删除");
    }
}
