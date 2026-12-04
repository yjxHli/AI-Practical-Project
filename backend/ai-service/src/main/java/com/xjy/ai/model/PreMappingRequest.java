package com.xjy.ai.model;

import java.util.List;

/**
 * 字段预映射请求（data-service 内部调用）：原始表头与首行数据。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping；spec.md#REQ-04。
 */
public record PreMappingRequest(List<String> headers, List<String> firstRow) {
}
