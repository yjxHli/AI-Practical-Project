package com.xjy.data.model;

/**
 * 岗位名称平均月薪行（岗位需求结构明细的平均月薪数据来源）。
 * 平均月薪取 salary_std 非空平均，无薪资数据时为 null。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 JobStructureVO。
 */
public class JobNameSalary {

    private String jobName;
    private Double avgSalary;

    public JobNameSalary() {
    }

    public JobNameSalary(String jobName, Double avgSalary) {
        this.jobName = jobName;
        this.avgSalary = avgSalary;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public Double getAvgSalary() {
        return avgSalary;
    }

    public void setAvgSalary(Double avgSalary) {
        this.avgSalary = avgSalary;
    }
}
