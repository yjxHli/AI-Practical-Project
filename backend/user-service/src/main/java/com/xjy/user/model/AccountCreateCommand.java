package com.xjy.user.model;

/**
 * 创建账号命令（REQ-02 v2.5 创建字段九项，不含状态/邮箱）。
 * Implements: spec.md#REQ-02、AC-65；plan.md#3.2 AccountCreateCmd。
 */
public record AccountCreateCommand(String name, String accountName, String password,
                                   String employeeNo, String department, String city,
                                   String roleCode, String dataScope, String permissionNote) {
}
