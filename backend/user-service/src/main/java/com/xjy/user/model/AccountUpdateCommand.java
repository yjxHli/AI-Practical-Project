package com.xjy.user.model;

/**
 * 维护账号命令（登录账号为凭证不随维护变更）。
 * Implements: spec.md#REQ-02；plan.md#3.2 AccountUpdateCmd。
 */
public record AccountUpdateCommand(String name, String employeeNo, String department, String city,
                                   String roleCode, String dataScope, String permissionNote) {
}
