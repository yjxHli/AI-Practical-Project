package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseAttachmentMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.model.CourseAttachmentEntity;
import com.xjy.curriculum.model.CourseAttachmentVO;
import com.xjy.storage.FileStorageClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

/**
 * 课程附件：上传（本地磁盘）、列表、下载。仅课程大纲/教学单元文档等课程附件，
 * 项目资源及其下载不实现（GAP-07）。
 * 单文件上限 50MB；文件缺失/课程不存在/附件不属该课程均显式失败。
 * Implements: spec.md#REQ-27、AC-32；plan.md#3.2 `/courses/{cid}/attachments`；db-design.md#TABLE-47。
 */
@Service
public class CourseAttachmentService {

    static final long MAX_FILE_SIZE_BYTES = 50L * 1024 * 1024;
    private static final int MAX_FILE_NAME_LENGTH = 255;

    private final CourseMapper courseMapper;
    private final CourseAttachmentMapper attachmentMapper;
    private final FileStorageClient fileStorageClient;
    private final Clock clock;

    public CourseAttachmentService(CourseMapper courseMapper,
                                   CourseAttachmentMapper attachmentMapper,
                                   FileStorageClient fileStorageClient, Clock clock) {
        this.courseMapper = courseMapper;
        this.attachmentMapper = attachmentMapper;
        this.fileStorageClient = fileStorageClient;
        this.clock = clock;
    }

    @Transactional
    public CourseAttachmentVO upload(long courseId, String originalFileName, byte[] content) {
        requireCourse(courseId);
        if (content == null || content.length == 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "课程附件不能为空");
        }
        if (content.length > MAX_FILE_SIZE_BYTES) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "课程附件超过 50MB 上限");
        }
        String originalName = normalizeFileName(originalFileName);
        String storedName = UUID.randomUUID() + extensionOf(originalName);
        String uploadId = "course-" + courseId + "-" + UUID.randomUUID();
        Path stored;
        fileStorageClient.createUpload(uploadId, storedName);
        try {
            fileStorageClient.saveChunk(uploadId, 0, content);
            stored = fileStorageClient.mergeChunks(uploadId, storedName);
        } finally {
            fileStorageClient.deleteUpload(uploadId);
        }
        CourseAttachmentEntity entity = new CourseAttachmentEntity();
        entity.setCourseId(courseId);
        entity.setOriginalName(originalName);
        entity.setStoredName(storedName);
        entity.setStoredPath(stored.toString());
        entity.setFileSize(content.length);
        entity.setUploadedAt(LocalDateTime.now(clock));
        attachmentMapper.insert(entity);
        return toVO(entity);
    }

    public List<CourseAttachmentVO> list(long courseId) {
        requireCourse(courseId);
        return attachmentMapper.listByCourse(courseId).stream().map(CourseAttachmentService::toVO)
                .toList();
    }

    public DownloadedAttachment download(long courseId, long attachmentId) {
        CourseAttachmentEntity entity = attachmentMapper.findById(attachmentId);
        if (entity == null || entity.getCourseId() == null || entity.getCourseId() != courseId) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程附件不存在: " + attachmentId);
        }
        Path path = Path.of(entity.getStoredPath());
        if (!Files.isRegularFile(path)) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程附件文件缺失: " + attachmentId);
        }
        try {
            return new DownloadedAttachment(entity.getOriginalName(), Files.readAllBytes(path));
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "课程附件读取失败: " + attachmentId);
        }
    }

    private void requireCourse(long courseId) {
        if (courseMapper.findById(courseId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
    }

    /** 去掉客户端路径前缀，并限制长度，避免展示名过长或包含目录。 */
    private static String normalizeFileName(String fileName) {
        String name = fileName == null ? "" : fileName;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.trim();
        if (name.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "课程附件文件名不能为空");
        }
        if (name.length() > MAX_FILE_NAME_LENGTH) {
            name = name.substring(name.length() - MAX_FILE_NAME_LENGTH);
        }
        return name;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        String ext = fileName.substring(dot);
        return ext.matches("\\.[A-Za-z0-9]{1,16}") ? ext : "";
    }

    private static CourseAttachmentVO toVO(CourseAttachmentEntity entity) {
        return new CourseAttachmentVO(entity.getId(), entity.getCourseId(),
                entity.getOriginalName(), entity.getFileSize(), entity.getUploadedAt());
    }

    /** 下载内容（原文件名 + 字节流）。 */
    public record DownloadedAttachment(String originalName, byte[] content) {
    }
}
