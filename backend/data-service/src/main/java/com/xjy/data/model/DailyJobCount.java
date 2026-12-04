package com.xjy.data.model;

import java.time.LocalDate;

/**
 * 按招聘需求发布日期的岗位计数行（统计聚合结果）。
 * Implements: spec.md#REQ-13、REQ-29、INV-06；plan.md#3.2。
 */
public class DailyJobCount {

    private LocalDate day;
    private long count;

    public DailyJobCount() {
    }

    public DailyJobCount(LocalDate day, long count) {
        this.day = day;
        this.count = count;
    }

    public static DailyJobCount of(LocalDate day, long count) {
        return new DailyJobCount(day, count);
    }

    public LocalDate getDay() {
        return day;
    }

    public void setDay(LocalDate day) {
        this.day = day;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
