package com.xjy.ai.model;

/**
 * 模型新增/修改命令：名称/服务商/接入方式/BaseURL/API Key/备注。
 * Implements: plan.md#3.2 /api/v1/admin/models ModelCmd；spec.md#REQ-67。
 */
public record ModelCommand(String modelName, String provider, String accessType, String baseUrl,
                           String apiKey, String remark) {
}
