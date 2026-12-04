package com.xjy.data.model;

import java.util.List;

/**
 * 字段映射视图：表头、首行、预匹配规则（来源/置信度/待确认）与企业行业匹配结果/待确认企业。
 * Implements: spec.md#REQ-04、AC-05、AC-78；plan.md#3.2 /imports/tasks/{id}/mapping、MappingViewVO。
 */
public record MappingViewVO(String taskCode, String fileName, Long fileSizeBytes,
                            Integer totalRecords, List<String> headers, List<String> firstRow,
                            List<MappingRuleVO> rules, List<CompanyIndustryView> companyIndustries) {

    /** 企业行业视图：仅文件未提供行业的企业出现；needConfirm 表示企业库无行业可匹配。 */
    public record CompanyIndustryView(String companyName, String matchedIndustry, boolean needConfirm) {
    }
}
