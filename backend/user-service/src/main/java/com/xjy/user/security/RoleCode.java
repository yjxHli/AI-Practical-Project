package com.xjy.user.security;

/**
 * 六类角色编码（与 db-design CK-23 一致，角色为代码常量、不建角色表）。
 * Implements: db-design.md#§8 RoleCode、CK-23；spec.md#REQ-63。
 */
public enum RoleCode {

    SYS_ADMIN("系统管理员"),
    SEC_ADMIN("安全管理员"),
    AUDITOR("审计员"),
    MAJOR_LEADER("专业负责人"),
    TEACHER("教师"),
    DATA_ANALYST("数据分析员");

    private final String displayName;

    RoleCode(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static RoleCode fromCode(String code) {
        for (RoleCode role : values()) {
            if (role.name().equals(code)) {
                return role;
            }
        }
        throw new IllegalArgumentException("未知角色编码：" + code);
    }
}
