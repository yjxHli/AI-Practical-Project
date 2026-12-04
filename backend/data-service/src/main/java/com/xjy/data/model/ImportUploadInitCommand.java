package com.xjy.data.model;

/**
 * 分片上传初始化请求：文件名/大小/md5（md5 仅登记，完整性由后续解析校验）。
 * Implements: plan.md#3.2 /api/v1/imports/upload/init；spec.md#REQ-03。
 */
public record ImportUploadInitCommand(String fileName, long fileSize, String md5) {
}
