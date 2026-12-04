package com.xjy.data.model;

/**
 * 按月去重技能标签数量行（统计聚合结果）。
 * Implements: spec.md#REQ-14、AC-18；plan.md#3.2。
 */
public class MonthlyTagCount {

    private int month;
    private long count;

    public MonthlyTagCount() {
    }

    public MonthlyTagCount(int month, long count) {
        this.month = month;
        this.count = count;
    }

    public static MonthlyTagCount of(int month, long count) {
        return new MonthlyTagCount(month, count);
    }

    public int getMonth() {
        return month;
    }

    public void setMonth(int month) {
        this.month = month;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
