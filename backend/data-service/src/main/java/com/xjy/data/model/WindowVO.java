package com.xjy.data.model;

import java.util.List;

/**
 * 调整窗口与四级评审进度：起止时间、当前阶段、各级状态/时间/负责人/待确认数/意见/操作人。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
public record WindowVO(String windowName, String startDate, String endDate,
                       String currentStage, List<ReviewStageVO> stages) {

    /** 评审阶段（系初审→课程委员会→院学术委员会→校长办公会）。 */
    public record ReviewStageVO(int stageOrder, String reviewLevel, String reviewStatus,
                                String reviewTime, String owner, Integer pendingCount,
                                String reviewOpinion, String operator) {
    }
}
