package com.xjy.data.mapper;

import com.xjy.data.model.MonthlyTagCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 技能标签热度统计（TABLE-16 job_record、TABLE-19 job_tag、TABLE-21 tag_mapping、TABLE-20 std_skill_tag）。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度复用 StatsMapper.jobDimensionFilters。
 * Implements: spec.md#REQ-14、AC-18；plan.md#3.2 `/api/v1/dashboard/skill-heat`。
 */
@Mapper
public interface SkillHeatMapper {

    /** 期间内去重技能标签数。 */
    long countDistinctTags(@Param("criteria") StatsCriteria criteria);

    /** 首次出现时间落在本期的技能标签数（季度比上季度、年度比上一年度）。 */
    long countNewTags(@Param("criteria") StatsCriteria criteria);

    /** 按月去重技能标签数量（用于柱状图，缺失月份由服务层补 0）。 */
    List<MonthlyTagCount> countDistinctTagsByMonth(@Param("criteria") StatsCriteria criteria);

    /** 期间内筛选范围岗位数据要求的标准技能标签 id（紧缺双向与课程侧快照比对，跨库无 Join）。 */
    List<Long> listStandardTagIds(@Param("criteria") StatsCriteria criteria);
}
