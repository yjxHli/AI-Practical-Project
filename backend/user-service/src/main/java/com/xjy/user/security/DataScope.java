package com.xjy.user.security;

/**
 * 数据范围枚举（三项，v2.23 取消“指定专业数据”）。
 * Implements: spec.md#REQ-63；db-design.md#CK-03。
 */
public enum DataScope {

    SCHOOL("全校"),
    READONLY("只读汇总"),
    ALL("全系统");

    private final String label;

    DataScope(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static DataScope fromCode(String code) {
        for (DataScope scope : values()) {
            if (scope.name().equals(code)) {
                return scope;
            }
        }
        throw new IllegalArgumentException("未知数据范围：" + code);
    }
}
