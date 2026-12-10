package com.xjy.data.model;

/**
 * 岗位名称 → 岗位族聚合行（用于岗位明细展示岗位族标签）。
 * Implements: spec.md#REQ-35；plan.md#3.2 `/api/v1/dashboard/job-details`。
 */
public class JobNameFamilyCount {

    private String jobName;
    private String jobFamily;
    private Long count;

    public JobNameFamilyCount() {
    }

    public JobNameFamilyCount(String jobName, String jobFamily, Long count) {
        this.jobName = jobName;
        this.jobFamily = jobFamily;
        this.count = count;
    }

    public String getJobName() {
        return jobName;
    }

    public void setJobName(String jobName) {
        this.jobName = jobName;
    }

    public String getJobFamily() {
        return jobFamily;
    }

    public void setJobFamily(String jobFamily) {
        this.jobFamily = jobFamily;
    }

    public Long getCount() {
        return count;
    }

    public void setCount(Long count) {
        this.count = count;
    }
}
