package com.xjy.data.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 目标企业清单摘要：清单总数（覆盖率分母）、最近导入时间、分页记录（分母核对）。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2 `/dashboard/enterprise-coverage/target-list`。
 */
public record TargetCompanySummaryVO(
    long total,
    LocalDateTime lastImportedAt,
    List<TargetCompanyVO> records) {
}
