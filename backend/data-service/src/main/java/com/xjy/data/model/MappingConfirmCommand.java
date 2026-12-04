package com.xjy.data.model;

import java.util.List;

/**
 * 人工确认完成提交：映射规则（含是否确认）+ 企业行业确认（仅文件未提供行业的企业需要）。
 * Implements: plan.md#3.2 PUT /imports/tasks/{id}/mapping；spec.md#REQ-04、AC-05。
 */
public record MappingConfirmCommand(List<Rule> rules, List<Industry> companyIndustries) {

    /** 映射规则：sourceCol 文件源字段，targetField 标准字段（空表示不导入该列），confirmed 人工确认标记。 */
    public record Rule(String sourceCol, String targetField, boolean confirmed) {
    }

    /** 企业行业确认：industry 为人工确认/采纳的行业值。 */
    public record Industry(String companyName, String industry, boolean confirmed) {
    }
}
