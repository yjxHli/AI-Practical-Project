package com.xjy.data.model;

import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.util.List;

/**
 * 岗位需求明细项：岗位名称、需求量、同比（该岗位需求量同比增速，无法计算显式标注）、核心技能要求。
 * 不包含紧缺指数与状态字段（v2.20 裁决，不保留占位）。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2 JobDetailVO。
 */
public record JobDetailVO(
    String jobName,
    long demandCount,
    ChangeRate yoy,
    List<String> coreSkills) {
}
