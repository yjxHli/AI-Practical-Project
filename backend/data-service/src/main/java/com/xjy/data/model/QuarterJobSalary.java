package com.xjy.data.model;

/**
 * 季度岗位聚合行：季度有效职位数与平均月薪（岗位需求结构组合图数据来源）。
 * 平均月薪取 salary_std 非空平均，无薪资数据时为 null。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 JobStructureVO。
 */
public class QuarterJobSalary {

    private int quarter;
    private long jobCount;
    private Double avgSalary;

    public QuarterJobSalary() {
    }

    public QuarterJobSalary(int quarter, long jobCount, Double avgSalary) {
        this.quarter = quarter;
        this.jobCount = jobCount;
        this.avgSalary = avgSalary;
    }

    public int getQuarter() {
        return quarter;
    }

    public void setQuarter(int quarter) {
        this.quarter = quarter;
    }

    public long getJobCount() {
        return jobCount;
    }

    public void setJobCount(long jobCount) {
        this.jobCount = jobCount;
    }

    public Double getAvgSalary() {
        return avgSalary;
    }

    public void setAvgSalary(Double avgSalary) {
        this.avgSalary = avgSalary;
    }
}
