package com.xjy.data.stats;

/**
 * 紧缺标签计数端口：课程维护的技能标签中未出现在筛选范围岗位数据里的数量。
 * 真实实现由 curriculum-service 课程技能快照提供（T161），本卡只依赖端口。
 * Implements: spec.md#REQ-14、AC-18；plan.md#3.2 `/api/v1/dashboard/skill-heat`。
 */
public interface ShortagePort {

    long countShortage(DashboardFilter filter);
}
