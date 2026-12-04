package com.xjy.data.model;

/**
 * 城市岗位需求计数行（区域对比 TOP6 数据来源，单位：个）。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2。
 */
public class CityJobCount {

    private String city;
    private long count;

    public CityJobCount() {
    }

    public CityJobCount(String city, long count) {
        this.city = city;
        this.count = count;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
