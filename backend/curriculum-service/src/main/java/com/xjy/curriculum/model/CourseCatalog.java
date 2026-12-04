package com.xjy.curriculum.model;

import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;

/**
 * 课程目录（CK-11）：专业核心课 / 专业方向课 / 实践课程。
 * Implements: spec.md#REQ-17、AC-22；db-design.md#CK-11。
 */
public enum CourseCatalog {

    CORE("专业核心课"),
    DIRECTION("专业方向课"),
    PRACTICE("实践课程");

    private final String label;

    CourseCatalog(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static CourseCatalog fromCode(String code) {
        for (CourseCatalog catalog : values()) {
            if (catalog.name().equals(code)) {
                return catalog;
            }
        }
        throw new ApiException(ErrorCode.PARAM_INVALID, "课程目录非法：" + code);
    }
}
