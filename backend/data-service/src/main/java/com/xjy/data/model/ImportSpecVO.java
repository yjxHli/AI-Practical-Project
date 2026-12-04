package com.xjy.data.model;

import java.util.List;

/**
 * 导入规范视图：格式与编码、必填字段、标准 15 字段字典、行业说明、技能字段说明、数据合规提醒。
 * Implements: spec.md#REQ-70、AC-81（v2.24）；plan.md#3.2 /imports/spec、ImportSpecVO。
 */
public record ImportSpecVO(List<String> supportedFormats, String formatNote, List<String> requiredFields,
                           List<FieldDict> fieldDictionary, String industryRule, String skillRule,
                           String compliance) {

    /** 标准字段字典项（field=映射字段名，label=中文表头）。 */
    public record FieldDict(String field, String label) {
    }
}
