package com.xjy.data.model;

import java.util.List;

/**
 * 看板与分析页筛选枚举：区域（工作城市）、行业与岗位族由后端数据字典提供，前端不再硬编码。
 * 区域/行业来自正式岗位记录去重结果；岗位族为固定四类枚举。
 * Implements: spec.md#REQ-12、REQ-39；plan.md#3.2 `/api/v1/dashboard/filter-options`。
 */
public record FilterOptionsVO(List<String> regions, List<String> industries,
                              List<JobFamilyOption> jobFamilies) {

    public record JobFamilyOption(String value, String label) {
    }
}
