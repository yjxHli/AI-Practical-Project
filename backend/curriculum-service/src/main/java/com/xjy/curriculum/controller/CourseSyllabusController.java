package com.xjy.curriculum.controller;

import com.xjy.curriculum.service.SyllabusExportService;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程大纲导出接口：单课程与整个课程体系，支持 PDF/Excel。
 * 预览复用课程列表/维护接口返回的 syllabus（无独立预览接口）。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{cid}/syllabus/export`、
 * `/course-systems/{id}/syllabus/export`（v3.42.0）。
 */
@RestController
@RequestMapping("/api/v1")
public class CourseSyllabusController {

    private final SyllabusExportService syllabusExportService;

    public CourseSyllabusController(SyllabusExportService syllabusExportService) {
        this.syllabusExportService = syllabusExportService;
    }

    @GetMapping("/courses/{courseId}/syllabus/export")
    public ResponseEntity<byte[]> exportCourse(@PathVariable long courseId,
                                               @RequestParam(required = false) String format) {
        return download(syllabusExportService.exportCourse(courseId, format));
    }

    @GetMapping("/course-systems/{systemId}/syllabus/export")
    public ResponseEntity<byte[]> exportSystem(@PathVariable long systemId,
                                               @RequestParam(required = false) String format) {
        return download(syllabusExportService.exportSystem(systemId, format));
    }

    private static ResponseEntity<byte[]> download(SyllabusExportService.ExportFile file) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.fileName() + "\"")
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }
}
