package com.xjy.data.model;

/**
 * 按岗位族与月份聚合的有效职位计数行（存量口径，来源 job_record）。
 * Implements: spec.md#REQ-29、AC-35；plan.md#3.2 `/api/v1/dashboard/job-trend`。
 */
public class JobFamilyMonthlyCount {

    private String jobFamily;
    private int year;
    private int month;
    private long count;

    public JobFamilyMonthlyCount() {
    }

    public JobFamilyMonthlyCount(String jobFamily, int year, int month, long count) {
        this.jobFamily = jobFamily;
        this.year = year;
        this.month = month;
        this.count = count;
    }

    public static JobFamilyMonthlyCount of(String jobFamily, int year, int month, long count) {
        return new JobFamilyMonthlyCount(jobFamily, year, month, count);
    }

    public String getJobFamily() {
        return jobFamily;
    }

    public void setJobFamily(String jobFamily) {
        this.jobFamily = jobFamily;
    }

    public int getYear() {
        return year;
    }

    public void setYear(int year) {
        this.year = year;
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
