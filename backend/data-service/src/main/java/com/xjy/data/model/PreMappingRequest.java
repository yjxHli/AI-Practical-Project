package com.xjy.data.model;

import java.util.List;

/**
 * 字段预映射请求（data-service → ai-service 内部契约）。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping；spec.md#REQ-04。
 */
public record PreMappingRequest(List<String> headers, List<String> firstRow) {
}
