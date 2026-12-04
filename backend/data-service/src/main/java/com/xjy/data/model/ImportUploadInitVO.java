package com.xjy.data.model;

/**
 * 分片上传初始化结果。
 * Implements: plan.md#3.2 /api/v1/imports/upload/init；spec.md#REQ-03。
 */
public record ImportUploadInitVO(String uploadId, long chunkSize) {
}
