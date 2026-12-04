package com.xjy.data.mapper;

import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFirstSeen;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 技能热度排行统计：当期频次/标签均薪、上期频次（同比）、全岗位均薪、标签首次出现日期。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09），与看板技能热度同源（ASM-10）。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2 `/api/v1/dashboard/skill-ranking`。
 */
@Mapper
public interface SkillRankingMapper {

    /** 当期按标准技能标签聚合的频次与标签岗位平均薪资。 */
    List<SkillTagStat> listTagStats(@Param("criteria") StatsCriteria criteria);

    /** 上期（上年同期）按标准技能标签聚合的频次，用于同比增速。 */
    List<TagFrequencyCount> listTagFrequency(@Param("criteria") StatsCriteria criteria);

    /** 当期筛选范围全岗位平均薪资（薪资溢价基准），无薪资数据时返回 null。 */
    Double averageSalary(@Param("criteria") StatsCriteria criteria);

    /** 各标准技能标签首次出现日期（不限时间范围，"新晋"判定用）。 */
    List<TagFirstSeen> listFirstSeenDates(@Param("criteria") StatsCriteria criteria);
}
