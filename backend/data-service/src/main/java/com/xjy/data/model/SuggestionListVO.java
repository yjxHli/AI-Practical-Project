package com.xjy.data.model;

import java.util.List;

/**
 * 建议清单：统计卡（总数+三类分布）+ 条目列表（按类型/状态筛选，加载全部）。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 SuggestionListVO。
 */
public record SuggestionListVO(SuggestionStats stats, List<SuggestionItemVO> items) {

    /**
     * 统计卡：全量口径，不受 Tab/状态筛选影响。
     * highPriorityCount=高优先级条数；directionNewCount/directionOptimizeCount、courseNewCount/
     * courseRefactorCount 按描述是否含“新增”区分新增与优化/重构（spec v2.55.0）。
     */
    public record SuggestionStats(long total, long directionCount, long courseContentCount,
                                  long skillPointCount, long highPriorityCount,
                                  long directionNewCount, long directionOptimizeCount,
                                  long courseNewCount, long courseRefactorCount) {
    }
}
