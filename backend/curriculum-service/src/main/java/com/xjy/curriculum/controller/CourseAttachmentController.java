package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseAttachmentVO;
import com.xjy.curriculum.service.CourseAttachmentService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.Result;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * 课程附件接口：上传/列表/下载（课程大纲、教学单元文档等）。项目资源下载不实现（GAP-07）。
 * Implements: spec.md#REQ-27、AC-32；plan.md#3.2 `/courses/{cid}/attachments`。
 */
@RestController
@RequestMapping("/api/v1/courses/{courseId}/attachments")
public class CourseAttachmentController {

    private final CourseAttachmentService courseAttachmentService;

    public CourseAttachmentController(CourseAttachmentService courseAttachmentService) {
        this.courseAttachmentService = courseAttachmentService;
    }

    @PostMapping
    public Result<CourseAttachmentVO> upload(@PathVariable long courseId,
                                             @RequestPart("file") MultipartFile file) {
        try {
            return Result.success(courseAttachmentService.upload(courseId,
                    file.getOriginalFilename(), file.getBytes()));
        } catch (IOException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "读取上传附件失败");
        }
    }

    @GetMapping
    public Result<List<CourseAttachmentVO>> list(@PathVariable long courseId) {
        return Result.success(courseAttachmentService.list(courseId));
    }

    @GetMapping("/{attachmentId}/download")
    public ResponseEntity<byte[]> download(@PathVariable long courseId,
                                           @PathVariable long attachmentId) {
        CourseAttachmentService.DownloadedAttachment file =
                courseAttachmentService.download(courseId, attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(file.originalName(), StandardCharsets.UTF_8).build().toString())
                .body(file.content());
    }
}
