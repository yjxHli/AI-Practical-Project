package com.xjy.user.security;

/**
 * 复核单状态（CK-17：PENDING 待复核 / APPROVED 已复核 / REJECTED 已驳回）。
 * Implements: spec.md#REQ-74、AC-92；db-design.md#CK-17、§8 ApprovalStatus。
 */
public enum ApprovalStatus {

    PENDING("待复核"),
    APPROVED("已复核"),
    REJECTED("已驳回");

    private final String label;

    ApprovalStatus(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }
}
