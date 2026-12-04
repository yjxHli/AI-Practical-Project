package com.xjy.data.mapper;

import com.xjy.data.stats.StatsQueryPolicy;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 标签首次出现汇总表（stat_tag_first_seen）维护 Mapper。
 * 仅供定时任务全量重建；统计查询走 SkillHeatMapper/SkillRankingMapper 的汇总 SQL。
 * Implements: plan.md#6.2 汇总表兜底、#4.3 性能保障；db-design.md#TABLE-48；spec.md#NFR-03。
 */
@Mapper
public interface TagFirstSeenSummaryMapper {

    int clear();

    int rebuild(@Param("scope") StatsQueryPolicy.Scope scope);
}
