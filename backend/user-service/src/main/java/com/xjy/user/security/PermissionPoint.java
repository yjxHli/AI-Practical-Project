package com.xjy.user.security;

/**
 * 17 项权限点（spec REQ-63 枚举清单；任务调度、备份恢复为占位权限点）。
 * Implements: spec.md#REQ-63、AC-75；db-design.md#TABLE-03 废止说明（代码常量）。
 */
public enum PermissionPoint {

    ACCOUNT_MANAGE("账号管理"),
    PARAM_CONFIG("参数配置"),
    TASK_SCHEDULE("任务调度"),
    BACKUP_RESTORE("备份恢复"),
    MODEL_CONFIG("模型配置"),
    DATA_IMPORT("数据导入"),
    DATA_QUALITY("数据质量管理"),
    TAG_MAINTAIN("标签维护"),
    TAG_CORRECT("标签校正"),
    SUGGESTION_REVIEW("建议审阅确认"),
    RESOURCE_DOWNLOAD("资源下载"),
    REPORT_COMPILE("报告编制"),
    REPORT_REVIEW("报告审阅"),
    EXPERT_OPINION("评审意见"),
    AUDIT_VIEW("审计查看"),
    AUDIT_EXPORT("审计导出"),
    KEY_OPERATION_APPROVAL("关键操作复核");

    private final String label;

    PermissionPoint(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
