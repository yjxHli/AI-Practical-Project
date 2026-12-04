package com.xjy.data.model;

import java.util.List;

/**
 * 分片上传进度（断点续传查询）。
 * Implements: plan.md#3.2 /api/v1/imports/upload/{uploadId}/status；spec.md#NFR-08、AC-86。
 */
public record ImportUploadStatusVO(List<Integer> uploadedSeqs) {
}
