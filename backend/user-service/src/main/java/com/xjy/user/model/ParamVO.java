package com.xjy.user.model;

/**
 * 参数配置项视图：key/value/说明（读取 Nacos 当前值）。
 * Implements: spec.md#REQ-63、AC-75；plan.md#3.2 /api/v1/admin/params。
 */
public record ParamVO(String key, String value, String description) {
}
