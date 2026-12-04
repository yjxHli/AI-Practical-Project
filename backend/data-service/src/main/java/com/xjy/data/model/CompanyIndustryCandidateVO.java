package com.xjy.data.model;

/**
 * 待确认企业行业（文件未提供行业且企业行业未匹配到时的候选项，只读不回写）。
 * Implements: spec.md#REQ-04, AC-04（标准 AC-05 行业确认链路的前置数据）；plan.md#3.2 MappingViewVO.companyIndustries。
 */
public record CompanyIndustryCandidateVO(String companyName, String matchedIndustry, boolean needConfirm) {
}
