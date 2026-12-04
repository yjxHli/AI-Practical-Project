package com.xjy.data.model;

/**
 * 看板统计报告导出请求：当前筛选条件（周期/区域/行业/岗位族）+ 导出格式。
 * Implements: spec.md#REQ-73、AC-90；plan.md#3.2 `/api/v1/dashboard/export`。
 */
public record DashboardExportCmd(String periodType, String periodValue, String region,
                                 String industry, String jobFamily, String format) {
}
