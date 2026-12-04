package com.xjy.curriculum.model;

/**
 * 课程目录计数行（GROUP BY catalog）。
 * Implements: spec.md#REQ-52、AC-52；db-design.md#TABLE-33。
 */
public class CatalogCount {

    private String catalog;
    private long count;

    public String getCatalog() {
        return catalog;
    }

    public void setCatalog(String catalog) {
        this.catalog = catalog;
    }

    public long getCount() {
        return count;
    }

    public void setCount(long count) {
        this.count = count;
    }
}
