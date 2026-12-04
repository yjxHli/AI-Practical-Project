package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseAttachmentMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.model.CourseAttachmentEntity;
import com.xjy.curriculum.model.CourseAttachmentVO;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.storage.LocalDiskFileStorageClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T200：课程附件测试（AC-32）。
 * 上传落盘+元数据入库、列表、下载；课程不存在/文件缺失/超出上限/项目资源不实现显式断言。
 * Implements: spec.md#REQ-27、AC-32；plan.md#3.2 `/courses/{cid}/attachments`。
 */
@DisplayName("CourseAttachmentService 课程附件（AC-32）")
class CourseAttachmentServiceTest {

    @TempDir
    Path tempDir;

    private CourseMapper courseMapper;
    private CourseAttachmentMapper attachmentMapper;
    private CourseAttachmentService service;

    @BeforeEach
    void setUp() {
        courseMapper = mock(CourseMapper.class);
        attachmentMapper = mock(CourseAttachmentMapper.class);
        Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
                ZoneId.of("Asia/Shanghai"));
        service = new CourseAttachmentService(courseMapper, attachmentMapper,
                new LocalDiskFileStorageClient(tempDir, Duration.ofHours(1)), clock);
        CourseEntity course = new CourseEntity();
        course.setId(1L);
        when(courseMapper.findById(1L)).thenReturn(course);
    }

    @Test
    @DisplayName("AC-32 上传课程附件：文件落本地磁盘、元数据入库、临时分片清理")
    void ac32_uploadStoresFileAndMetadata() throws IOException {
        byte[] content = "课程大纲内容".getBytes(StandardCharsets.UTF_8);
        when(attachmentMapper.insert(any(CourseAttachmentEntity.class))).thenAnswer(invocation -> {
            CourseAttachmentEntity entity = invocation.getArgument(0);
            entity.setId(7L);
            return 1;
        });

        CourseAttachmentVO vo = service.upload(1L, "课程大纲.docx", content);

        assertThat(vo.id()).isEqualTo(7L);
        assertThat(vo.originalName()).isEqualTo("课程大纲.docx");
        assertThat(vo.fileSize()).isEqualTo(content.length);
        assertThat(vo.uploadedAt()).isNotNull();
        ArgumentCaptor<CourseAttachmentEntity> entity =
                ArgumentCaptor.forClass(CourseAttachmentEntity.class);
        verify(attachmentMapper).insert(entity.capture());
        Path stored = Path.of(entity.getValue().getStoredPath());
        assertThat(Files.readAllBytes(stored)).isEqualTo(content);
        assertThat(entity.getValue().getStoredName()).endsWith(".docx");
        try (var uploads = Files.list(tempDir.resolve("uploads"))) {
            assertThat(uploads.toList()).isEmpty();
        }
    }

    @Test
    @DisplayName("AC-32 课程不存在：显式 404，不落盘不入库")
    void ac32_missingCourseIsNotFound() {
        when(courseMapper.findById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.upload(9L, "a.txt", "x".getBytes()))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(attachmentMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-32 空附件/超过 50MB：显式 400/413，不落盘")
    void ac32_invalidSizeIsRejected() {
        assertThatThrownBy(() -> service.upload(1L, "a.txt", new byte[0]))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);

        byte[] tooLarge = new byte[(int) CourseAttachmentService.MAX_FILE_SIZE_BYTES + 1];
        assertThatThrownBy(() -> service.upload(1L, "a.txt", tooLarge))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PAYLOAD_TOO_LARGE);
        verify(attachmentMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-32 文件名为空：显式 400")
    void ac32_blankFileNameIsRejected() {
        assertThatThrownBy(() -> service.upload(1L, " ", "x".getBytes()))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }

    @Test
    @DisplayName("AC-32 附件列表按课程返回")
    void ac32_listByCourse() {
        when(attachmentMapper.listByCourse(1L)).thenReturn(List.of(
                attachment(1L, 1L, "大纲.pdf", 100L),
                attachment(2L, 1L, "单元设计.docx", 200L)));

        List<CourseAttachmentVO> list = service.list(1L);

        assertThat(list).extracting(CourseAttachmentVO::originalName)
                .containsExactly("大纲.pdf", "单元设计.docx");
    }

    @Test
    @DisplayName("AC-32 下载课程附件：返回原文件名与内容；文件缺失/不属该课程显式 404")
    void ac32_downloadReturnsContentAndChecksOwnership() throws IOException {
        Path file = tempDir.resolve("unit.docx");
        Files.writeString(file, "单元内容", StandardCharsets.UTF_8);
        when(attachmentMapper.findById(3L)).thenReturn(attachment(3L, 1L, "单元.docx",
                Files.size(file), file.toString()));

        CourseAttachmentService.DownloadedAttachment downloaded = service.download(1L, 3L);

        assertThat(downloaded.originalName()).isEqualTo("单元.docx");
        assertThat(new String(downloaded.content(), StandardCharsets.UTF_8)).isEqualTo("单元内容");

        when(attachmentMapper.findById(4L)).thenReturn(attachment(4L, 2L, "别的课程.docx", 1L,
                file.toString()));
        assertThatThrownBy(() -> service.download(1L, 4L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);

        when(attachmentMapper.findById(5L)).thenReturn(attachment(5L, 1L, "缺失.docx", 1L,
                tempDir.resolve("not-exists.docx").toString()));
        assertThatThrownBy(() -> service.download(1L, 5L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private static CourseAttachmentEntity attachment(long id, long courseId, String name,
                                                     long size) {
        return attachment(id, courseId, name, size, "");
    }

    private static CourseAttachmentEntity attachment(long id, long courseId, String name,
                                                     long size, String path) {
        CourseAttachmentEntity entity = new CourseAttachmentEntity();
        entity.setId(id);
        entity.setCourseId(courseId);
        entity.setOriginalName(name);
        entity.setFileSize(size);
        entity.setStoredPath(path);
        return entity;
    }
}
