package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;

/**
 * 人才供给演示数据只读 Mapper：按周期汇总月度供给人数，供分析页人才供需比使用。
 * 数据来源为演示表 talent_supply_demo（月度候选人才数），缺少数据时返回 0，由服务层显式“无法计算”。
 * Implements: spec.md#REQ-39、AC-41（2026-12-08 用户裁决：供需比演示口径）；plan.md#3.2 `/analysis/kpi`。
 */
@Mapper
public interface TalentSupplyMapper {

    /** 指定周期内月度供给人数合计（含首尾月份）。 */
    @Select("SELECT COALESCE(SUM(supply_count), 0) FROM talent_supply_demo"
            + " WHERE stat_month >= #{start} AND stat_month <= #{end}")
    long sumSupply(@Param("start") LocalDate start, @Param("end") LocalDate end);
}
