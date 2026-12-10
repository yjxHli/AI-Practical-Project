package com.xjy.data.model;

import com.xjy.data.stats.StatsCalculator.ChangeRate;
import java.util.List;

/**
 * 岗位需求明细项：岗位名称、岗位族、需求量、同比、核心技能要求、紧缺指数与状态。
 * 紧缺指数 = 需求量 min-max 分位×60% + 同比增速 min-max 分位×40%（无同比时仅用需求分位）；
 * 状态：≥80 紧缺、60~79 关注、<60 平稳。
 * Implements: spec.md#REQ-35、AC-37（2026-12-04 用户裁决恢复紧缺指数与状态列）；plan.md#3.2 JobDetailVO。
 */
public record JobDetailVO(
    String jobName,
    String jobFamily,
    long demandCount,
    ChangeRate yoy,
    List<String> coreSkills,
    Double shortageIndex,
    String shortageStatus) {
}
