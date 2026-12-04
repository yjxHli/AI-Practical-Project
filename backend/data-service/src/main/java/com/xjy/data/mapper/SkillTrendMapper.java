package com.xjy.data.mapper;

import com.xjy.data.model.TagJobNameCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 技能热度趋势补充统计：标准技能标签的关联岗位名称聚合（主要岗位与关联岗位数）。
 * 统计口径经 StatsQueryPolicy.where(scope)（AD-09）。
 * Implements: spec.md#REQ-42、AC-43；plan.md#3.2 `/api/v1/analysis/skill-trend`（v3.36.0）。
 */
@Mapper
public interface SkillTrendMapper {

    /** 按标准技能标签+岗位名称聚合的需求次数（同一标签的行数=关联岗位数）。 */
    List<TagJobNameCount> listTagJobNames(@Param("criteria") StatsCriteria criteria);
}
