package com.xjy.user.security;

/**
 * 关键操作复核类型（REQ-74 高危操作清单，清单可扩展）。
 * Implements: spec.md#REQ-74、AC-92；db-design.md#§8 ApprovalOperationType。
 */
public enum ApprovalOperationType {

    ACCOUNT_CREATE("账号创建"),
    ACCOUNT_DISABLE("账号停用"),
    PASSWORD_RESET("密码重置"),
    ROLE_PERM_CHANGE("角色权限变更"),
    MODEL_KEY_CONFIG("模型 Key 配置"),
    PARAM_CONFIG("参数配置"),
    BACKUP_RESTORE("备份恢复");

    private final String label;

    ApprovalOperationType(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static ApprovalOperationType fromCode(String code) {
        for (ApprovalOperationType type : values()) {
            if (type.name().equals(code)) {
                return type;
            }
        }
        throw new IllegalArgumentException("未知复核操作类型：" + code);
    }
}
