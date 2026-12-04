package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.ImportUploadInitCommand;
import com.xjy.data.model.ImportUploadInitVO;
import com.xjy.data.model.ImportUploadStatusVO;
import com.xjy.storage.FileStorageClient;
import com.xjy.storage.FileStorageException;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 分片上传：初始化/分片落盘/断点查询/合并，超限与缺失显式失败。
 * Implements: spec.md#REQ-03、NFR-07、NFR-08、AC-86；plan.md#1.2 UH-07/UH-08、#3.2 上传接口表。
 */
@Service
public class ImportUploadService {

    private static final Logger log = LoggerFactory.getLogger(ImportUploadService.class);
    private static final long CHUNK_SIZE_BYTES = 10L * 1024 * 1024;

    private final FileStorageClient fileStorageClient;
    private final ImportProperties importProperties;
    private final ImportTaskService importTaskService;
    private final Map<String, UploadSession> sessions = new ConcurrentHashMap<>();

    public ImportUploadService(FileStorageClient fileStorageClient, ImportProperties importProperties,
                               ImportTaskService importTaskService) {
        this.fileStorageClient = fileStorageClient;
        this.importProperties = importProperties;
        this.importTaskService = importTaskService;
    }

    public ImportUploadInitVO init(ImportUploadInitCommand command) {
        if (command == null || command.fileName() == null || command.fileName().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件名不能为空");
        }
        if (command.fileSize() <= 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "文件大小必须为正数");
        }
        if (command.fileSize() > importProperties.getMaxFileSize().toBytes()) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE,
                    "文件超过大小上限（" + importProperties.getMaxFileSize() + "）");
        }
        String uploadId = UUID.randomUUID().toString().replace("-", "");
        fileStorageClient.createUpload(uploadId, command.fileName());
        sessions.put(uploadId, new UploadSession(command.fileName(), command.fileSize(),
                command.md5(), Instant.now()));
        log.info("分片上传初始化 uploadId={}, fileName={}, fileSize={}",
                uploadId, command.fileName(), command.fileSize());
        return new ImportUploadInitVO(uploadId, CHUNK_SIZE_BYTES);
    }

    public ImportUploadStatusVO uploadChunk(String uploadId, int seq, byte[] content) {
        requireSession(uploadId);
        if (seq < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "分片序号非法: " + seq);
        }
        if (content == null || content.length == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "分片内容不能为空");
        }
        fileStorageClient.saveChunk(uploadId, seq, content);
        return status(uploadId);
    }

    /** 已上传分片查询：未初始化且无任何分片时显式 404，不静默返回空进度。 */
    public ImportUploadStatusVO status(String uploadId) {
        List<Integer> uploadedSeqs = fileStorageClient.uploadedChunks(uploadId);
        if (!sessions.containsKey(uploadId) && uploadedSeqs.isEmpty()) {
            throw new ApiException(ErrorCode.NOT_FOUND, "上传会话不存在: " + uploadId);
        }
        return new ImportUploadStatusVO(uploadedSeqs);
    }

    public ImportTaskVO complete(String uploadId) {
        UploadSession session = requireSession(uploadId);
        Path merged;
        try {
            merged = fileStorageClient.mergeChunks(uploadId, session.fileName());
        } catch (FileStorageException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "分片缺失或不完整：" + ex.getMessage());
        }
        long size = sizeOf(merged);
        if (size != session.fileSize()) {
            fileStorageClient.deleteFile(merged);
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "合并后文件大小与声明不一致：声明=" + session.fileSize() + "，实际=" + size);
        }
        // 先建任务：生成失败时保留分片与会话，允许用户重试合并。
        ImportTaskVO task = importTaskService.createFromUpload(merged, session.fileName(), size);
        fileStorageClient.deleteUpload(uploadId);
        sessions.remove(uploadId);
        log.info("分片上传完成并生成导入任务 uploadId={}, fileName={}, size={}, taskCode={}",
                uploadId, session.fileName(), size, task.taskCode());
        return task;
    }

    private UploadSession requireSession(String uploadId) {
        UploadSession session = sessions.get(uploadId);
        if (session == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "上传会话不存在: " + uploadId);
        }
        return session;
    }

    private static long sizeOf(Path file) {
        try {
            return Files.size(file);
        } catch (IOException ex) {
            throw new FileStorageException("合并文件大小读取失败: " + file, ex);
        }
    }

    private record UploadSession(String fileName, long fileSize, String md5, Instant createdAt) {
    }
}
