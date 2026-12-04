package com.xjy.curriculum.model;

import java.time.LocalDateTime;

/**
 * 课程附件视图（下载时不返回存储路径，避免暴露服务端目录）。
 * Implements: spec.md#REQ-27、AC-32；plan.md#3.2 `/courses/{cid}/attachments`。
 */
public record CourseAttachmentVO(Long id, Long courseId, String originalName, long fileSize,
                                 LocalDateTime uploadedAt) {
}
