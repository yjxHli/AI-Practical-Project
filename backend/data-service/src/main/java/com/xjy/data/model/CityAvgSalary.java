package com.xjy.data.model;

import java.math.BigDecimal;

/**
 * 城市平均月薪聚合行（最高薪酬城市数据来源）。
 * Implements: spec.md#REQ-41、AC-42；plan.md#3.2 `/api/v1/analysis/job-structure`。
 */
public class CityAvgSalary {

    private String city;
    private BigDecimal avgSalary;

    public CityAvgSalary() {
    }

    public CityAvgSalary(String city, BigDecimal avgSalary) {
        this.city = city;
        this.avgSalary = avgSalary;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public BigDecimal getAvgSalary() {
        return avgSalary;
    }

    public void setAvgSalary(BigDecimal avgSalary) {
        this.avgSalary = avgSalary;
    }
}
