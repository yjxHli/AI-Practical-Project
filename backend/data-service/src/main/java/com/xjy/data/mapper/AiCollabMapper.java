package com.xjy.data.mapper;

import com.xjy.data.model.AiCollabTypeCount;
import com.xjy.data.stats.StatsCriteria;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * AI 协同岗位子类统计：按 ai_collab_type 聚合 AI 协同岗位（AI 打标输出，INV-04 不可修正）。
 * 口径经 StatsQueryPolicy.where(scope)（AD-09）；筛选维度随条件进入 SQL。
 * Implements: spec.md#REQ-30、AC-72；plan.md#3.2 `/api/v1/dashboard/ai-collab`。
 */
@Mapper
public interface AiCollabMapper {

    /** 期间内按 AI 协同子类聚合的岗位数（仅 AI_APP_DEV/AI_TEST_OPS；非协同不入统计）。 */
    List<AiCollabTypeCount> countByCollabType(@Param("criteria") StatsCriteria criteria);
}
