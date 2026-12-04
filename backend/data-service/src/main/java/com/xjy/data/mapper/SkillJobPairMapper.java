package com.xjy.data.mapper;

import com.xjy.data.model.TagPairCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 技能共现统计：同一有效职位中两标准技能标签共同出现的职位数。
 * 统计口径经 StatsQueryPolicy.where(scope)（AD-09）。
 * Implements: spec.md#REQ-43、AC-44；plan.md#3.2 `/api/v1/analysis/skill-job-matrix`（v3.37.0）。
 */
@Mapper
public interface SkillJobPairMapper {

    /** 两两标准技能标签共同出现的职位数（tagId1 &lt; tagId2，按共同职位数降序）。 */
    List<TagPairCount> listTagPairs(@Param("criteria") StatsCriteria criteria);
}
