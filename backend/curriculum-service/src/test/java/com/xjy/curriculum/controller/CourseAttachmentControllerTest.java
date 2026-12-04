package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseAttachmentVO;
import com.xjy.curriculum.service.CourseAttachmentService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.RequestMapping;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T200：课程附件 API 契约测试（AC-32）。
 * 上传/列表/下载可用；项目资源下载不实现（GAP-07）。
 * Implements: spec.md#REQ-27、AC-32；plan.md#3.2 `/courses/{cid}/attachments`。
 */
@DisplayName("课程附件 API（REQ-27/AC-32）")
class CourseAttachmentControllerTest {

    private CourseAttachmentService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(CourseAttachmentService.class);
        mockMvc = MockMvcBuilders.standaloneSetup(new CourseAttachmentController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-32 POST 上传课程附件返回元数据")
    void ac32_uploadReturnsMetadata() throws Exception {
        byte[] content = "hi".getBytes(StandardCharsets.UTF_8);
        when(service.upload(eq(1L), eq("大纲.txt"), eq(content))).thenReturn(
                new CourseAttachmentVO(7L, 1L, "大纲.txt", content.length,
                        LocalDateTime.of(2026, 11, 30, 10, 0)));

        mockMvc.perform(multipart("/api/v1/courses/1/attachments")
                        .file(new MockMultipartFile("file", "大纲.txt", "text/plain", content)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(7))
                .andExpect(jsonPath("$.data.originalName").value("大纲.txt"))
                .andExpect(jsonPath("$.data.fileSize").value(2));
    }

    @Test
    @DisplayName("AC-32 GET 附件列表")
    void ac32_listAttachments() throws Exception {
        when(service.list(1L)).thenReturn(List.of(
                new CourseAttachmentVO(1L, 1L, "大纲.pdf", 100L, LocalDateTime.now())));

        mockMvc.perform(get("/api/v1/courses/1/attachments"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].originalName").value("大纲.pdf"));
    }

    @Test
    @DisplayName("AC-32 GET 下载课程附件：返回文件流与下载头")
    void ac32_downloadReturnsFileStream() throws Exception {
        byte[] content = "课程资源".getBytes(StandardCharsets.UTF_8);
        when(service.download(1L, 2L)).thenReturn(
                new CourseAttachmentService.DownloadedAttachment("大纲.txt", content));

        mockMvc.perform(get("/api/v1/courses/1/attachments/2/download"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment")))
                .andExpect(content().bytes(content));
    }

    @Test
    @DisplayName("GAP-07 项目资源及其下载不实现：控制器无项目资源路由")
    void gap07_projectResourceRoutesNotExposed() {
        List<String> paths = Arrays.stream(CourseAttachmentController.class.getDeclaredMethods())
                .map(method -> AnnotatedElementUtils.findMergedAnnotation(method,
                        RequestMapping.class))
                .filter(Objects::nonNull)
                .flatMap(mapping -> Arrays.stream(mapping.path()))
                .toList();

        assertThat(paths).noneMatch(path -> path.toLowerCase().contains("project"));
    }
}
