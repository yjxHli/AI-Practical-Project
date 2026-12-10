package com.xjy.data.model;

import java.time.LocalDate;

/**
 * 调整窗口行（adjustment_window，评审状态持久化）。
 * Implements: spec.md#REQ-49、AC-49；db-design.md TABLE-25。
 */
public class AdjustmentWindowEntity {
    private Long id;
    private String windowName;
    private LocalDate startDate;
    private LocalDate endDate;
    private String currentStage;
    private String reviewStagesJson;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getWindowName() {
        return windowName;
    }

    public void setWindowName(String windowName) {
        this.windowName = windowName;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }

    public String getCurrentStage() {
        return currentStage;
    }

    public void setCurrentStage(String currentStage) {
        this.currentStage = currentStage;
    }

    public String getReviewStagesJson() {
        return reviewStagesJson;
    }

    public void setReviewStagesJson(String reviewStagesJson) {
        this.reviewStagesJson = reviewStagesJson;
    }
}
