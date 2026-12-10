package com.xjy.data.model;

/**
 * 新兴技能预警：技能名称、同比增速、课程覆盖率（是否被课程技能点覆盖）、预警等级。
 * 口径：滚动 12 个月（所选周期对比上年同期）技能需求同比增长；覆盖率 100=已覆盖，0=未覆盖，null=课程侧不可用。
 * Implements: spec.md#REQ-15（2026-12-04 用户裁决新增预警卡）；plan.md#3.2 `/api/v1/dashboard/emerging-warnings`。
 */
public record EmergingWarningVO(
    String skillName,
    Double growthPercent,
    Integer courseCoveragePercent,
    String warningLevel) {
}
