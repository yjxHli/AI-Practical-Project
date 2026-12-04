package com.xjy.data.model;

/**
 * 岗位名称需求量聚合行（岗位需求明细数据来源）。
 * Implements: spec.md#REQ-35、AC-37；plan.md#3.2。
 */
public class JobNameDemandCount {

    private String jobName;
    private long count;

    public JobNameDemandCount() {
    }

    public JobNameDemandCount(String jobName, long count) {
        this.jobName = jobName;
        this.count = count;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
