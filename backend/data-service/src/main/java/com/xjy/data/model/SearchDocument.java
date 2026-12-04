package com.xjy.data.model;

import org.springframework.data.annotation.Id;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;

/**
 * 全局检索只读索引文档（岗位/技能/企业）。
 * MySQL 为权威源，ES 仅承载检索副本；索引由 SearchIndexService 全量刷新。
 * Implements: plan.md#3.78.0 AD-13 /api/v1/global/search；spec.md#REQ-40。
 */
@Document(indexName = SearchDocument.INDEX_NAME, createIndex = false)
public class SearchDocument {

    public static final String INDEX_NAME = "talent_search";
    public static final String TYPE_JOB = "JOB";
    public static final String TYPE_SKILL = "SKILL";
    public static final String TYPE_COMPANY = "COMPANY";

    @Id
    private String id;

    @Field(type = FieldType.Keyword)
    private String type;

    @Field(type = FieldType.Text)
    private String title;

    @Field(type = FieldType.Text)
    private String subtitle;

    public SearchDocument() {
    }

    public SearchDocument(String id, String type, String title, String subtitle) {
        this.id = id;
        this.type = type;
        this.title = title;
        this.subtitle = subtitle;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSubtitle() {
        return subtitle;
    }

    public void setSubtitle(String subtitle) {
        this.subtitle = subtitle;
    }
}
