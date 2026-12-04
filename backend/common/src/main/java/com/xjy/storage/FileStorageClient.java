package com.xjy.storage;

import java.nio.file.Path;
import java.util.List;

/**
 * 本地磁盘文件存储客户端：分片上传/合并/删除/过期清理。
 * Implements: plan.md#1.4 AD-07（本地磁盘裁决）；spec.md#NFR-07、NFR-08。
 */
public interface FileStorageClient {

    void createUpload(String uploadId, String fileName);

    void saveChunk(String uploadId, int seq, byte[] content);

    List<Integer> uploadedChunks(String uploadId);

    /**
     * 合并分片为完整文件；分片缺失或上传不存在时显式失败。
     */
    Path mergeChunks(String uploadId, String fileName);

    void deleteUpload(String uploadId);

    void deleteFile(Path file);

    /**
     * 清理超过保留期仍未被合并的上传目录。
     *
     * @return 清理的上传目录数量
     */
    int cleanupExpiredUploads();
}
