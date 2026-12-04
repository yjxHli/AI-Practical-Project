package com.xjy.data.model;

import java.util.List;

/**
 * 技能热度排行响应：Top N 技能综合得分、增长率与"新晋"标签（首次出现且入榜）。
 * 得分满分 100（进度条满分 100）；权重由 Nacos 配置（skill.heat.*，变更即时生效）。
 * Implements: spec.md#REQ-32、AC-96；plan.md#3.2 SkillRankingVO。
 */
public record SkillRankingVO(
    List<RankingItem> items,
    int topN,
    long totalTags) {

    /** 排行项：rank 从 1 开始；growthRatePercent 为同比增速（上期为 0 时按 100% 处理）。 */
    public record RankingItem(
        int rank,
        Long tagId,
        String tagName,
        long frequency,
        Double growthRatePercent,
        double heatScore,
        boolean isNew) {
    }
}
