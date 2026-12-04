package com.xjy.curriculum.model;

import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;

/**
 * 布鲁姆认知层级（CK-13，六级）。
 * Implements: spec.md#REQ-18、AC-23；db-design.md#§8 BloomLevel、CK-13。
 */
public enum BloomLevel {

    REMEMBER("识记"),
    UNDERSTAND("理解"),
    APPLY("应用"),
    ANALYZE("分析"),
    EVALUATE("评价"),
    CREATE("创造");

    private final String label;

    BloomLevel(String label) {
        this.label = label;
    }

    public String getLabel() {
        return label;
    }

    public static BloomLevel fromCode(String code) {
        for (BloomLevel level : values()) {
            if (level.name().equals(code)) {
                return level;
            }
        }
        throw new ApiException(ErrorCode.PARAM_INVALID, "布鲁姆层级非法：" + code);
    }
}
