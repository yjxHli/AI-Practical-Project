package com.xjy.data.model;

/**
 * 数据覆盖企业卡响应：去重企业主体数、本期新增（首次入库）、覆盖城市数、目标企业覆盖率。
 * 覆盖率=目标清单中已有数据企业数÷清单总数；清单缺失时 percent 为 null（基准缺失）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 EnterpriseCoverageVO、#1.2 GAP-03。
 */
public record EnterpriseCoverageVO(
    long companyCount,
    long newCompanyCount,
    long cityCount,
    long targetCompanyTotal,
    long matchedTargetCompanyCount,
    Double targetCoveragePercent,
    String dataScopeLabel) {
}
