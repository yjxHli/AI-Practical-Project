package com.xjy.data.model;

import java.util.List;

/**
 * 报告评审与发布进度（展示性信息，不做流程引擎）。
 * 读取 review_progress_json；缺失时阶段列表为空、专家人数/截止时间为 null。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-progress`。
 */
public record ReviewProgressVO(Integer expertCount, String opinionDeadline, boolean viewed,
                               List<ReviewStage> stages) {

    /** 单个评审阶段：院内汇总与初审 → 校领导审阅 → 外部专家评审 → 成果发布与归档。 */
    public record ReviewStage(String reportReviewStage, String reviewStatus, String reviewTime,
                              String reviewer) {
    }
}
