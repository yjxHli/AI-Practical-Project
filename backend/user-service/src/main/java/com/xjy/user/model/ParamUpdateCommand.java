package com.xjy.user.model;

/**
 * 参数变更命令：value 必填，description 可空（仅用于复核快照留痕）。
 * Implements: spec.md#REQ-63、REQ-74、AC-92；plan.md#3.2 /api/v1/admin/params/{key}。
 */
public record ParamUpdateCommand(String value, String description) {
}
