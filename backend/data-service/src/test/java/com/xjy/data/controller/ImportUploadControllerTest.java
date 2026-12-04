package com.xjy.data.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.config.ImportProperties;
import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.service.ImportTaskService;
import com.xjy.data.service.ImportUploadService;
import com.xjy.storage.FileStorageClient;
import com.xjy.storage.LocalDiskFileStorageClient;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.util.unit.DataSize;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T060：分片上传契约测试（init/chunk/status/complete，超限/断点/合并）。
 * Implements: spec.md#REQ-03、NFR-07、NFR-08、AC-86；plan.md#1.2 UH-07/UH-08、#3.2 上传接口表。
 */
class ImportUploadControllerTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockMvc mockMvc;
    private Path mergedFile;

    @BeforeEach
    void setUp() {
        createMockMvc(DataSize.ofGigabytes(3));
    }

    private void createMockMvc(DataSize maxFileSize) {
        ImportProperties properties = new ImportProperties();
        properties.setMaxFileSize(maxFileSize);
        FileStorageClient storage = new LocalDiskFileStorageClient(tempDir, Duration.ofHours(1));
        ImportTaskService importTaskService = mock(ImportTaskService.class);
        when(importTaskService.createFromUpload(any(), anyString(), anyLong()))
                .thenAnswer(invocation -> {
                    mergedFile = invocation.getArgument(0);
                    return new ImportTaskVO(1L, "IMP-20261127-001", invocation.getArgument(1),
                            invocation.getArgument(2), 1, "PENDING", List.of());
                });
        ImportUploadService service = new ImportUploadService(storage, properties, importTaskService);
        mockMvc = MockMvcBuilders.standaloneSetup(new ImportUploadController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private String initUpload(String fileName, long fileSize) throws Exception {
        String body = "{\"fileName\":\"" + fileName + "\",\"fileSize\":" + fileSize + ",\"md5\":\"md5-test\"}";
        String json = mockMvc.perform(post("/api/v1/imports/upload/init")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.uploadId").isNotEmpty())
                .andExpect(jsonPath("$.data.chunkSize").isNumber())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(json).path("data").path("uploadId").asText();
    }

    private ResultActions uploadChunk(String uploadId, int seq, String content) throws Exception {
        MockMultipartFile file = new MockMultipartFile(
                "file", "chunk.bin", MediaType.APPLICATION_OCTET_STREAM_VALUE,
                content.getBytes(StandardCharsets.UTF_8));
        return mockMvc.perform(multipart("/api/v1/imports/upload/chunk")
                .file(file)
                .param("uploadId", uploadId)
                .param("seq", String.valueOf(seq))
                .with(request -> {
                    request.setMethod("PUT");
                    return request;
                }));
    }

    @Test
    @DisplayName("AC-86 初始化上传：返回 uploadId 与配置的分片大小")
    void ac86_initUpload_returnsUploadIdAndChunkSize() throws Exception {
        String uploadId = initUpload("jobs.xlsx", 8);

        assertThat(uploadId).isNotBlank();
        mockMvc.perform(get("/api/v1/imports/upload/{uploadId}/status", uploadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadedSeqs").isEmpty());
    }

    @Test
    @DisplayName("AC-86 ac86_overLimit_rejected：超过配置上限显式 413 并提示超限")
    void ac86_overLimit_rejected() throws Exception {
        createMockMvc(DataSize.ofBytes(5));

        mockMvc.perform(post("/api/v1/imports/upload/init")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"jobs.xlsx\",\"fileSize\":6,\"md5\":\"md5\"}"))
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("PAYLOAD_TOO_LARGE"))
                .andExpect(jsonPath("$.message").value(containsString("超过")))
                .andExpect(jsonPath("$.message").value(containsString("5B")));
    }

    @Test
    @DisplayName("AC-86 ac86_resumeUpload：中断后可查询已上传分片并继续上传，完成合并")
    void ac86_resumeUpload() throws Exception {
        String uploadId = initUpload("jobs.csv", 8);

        uploadChunk(uploadId, 0, "AAAA")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadedSeqs[0]").value(0));

        mockMvc.perform(get("/api/v1/imports/upload/{uploadId}/status", uploadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadedSeqs.length()").value(1))
                .andExpect(jsonPath("$.data.uploadedSeqs[0]").value(0));

        uploadChunk(uploadId, 1, "BBBB")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.uploadedSeqs.length()").value(2));

        mockMvc.perform(post("/api/v1/imports/upload/{uploadId}/complete", uploadId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.id").value(1))
                .andExpect(jsonPath("$.data.taskCode").value("IMP-20261127-001"))
                .andExpect(jsonPath("$.data.fileName").value("jobs.csv"))
                .andExpect(jsonPath("$.data.status").value("PENDING"));

        assertThat(Files.readString(mergedFile)).isEqualTo("AAAABBBB");
    }

    @Test
    @DisplayName("AC-86 分片缺失时合并显式失败（不产生半成品由用户误用）")
    void ac86_completeWithMissingChunk_failsExplicitly() throws Exception {
        String uploadId = initUpload("jobs.csv", 6);
        uploadChunk(uploadId, 0, "AAAA").andExpect(status().isOk());
        uploadChunk(uploadId, 2, "CC").andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/imports/upload/{uploadId}/complete", uploadId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value(containsString("分片")));
    }

    @Test
    @DisplayName("AC-86 合并后大小与声明不一致时显式失败")
    void ac86_completeWithSizeMismatch_failsExplicitly() throws Exception {
        String uploadId = initUpload("jobs.csv", 100);
        uploadChunk(uploadId, 0, "AAAA").andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/imports/upload/{uploadId}/complete", uploadId))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"))
                .andExpect(jsonPath("$.message").value(containsString("大小与声明不一致")));
    }

    @Test
    @DisplayName("AC-86 未知 uploadId 查询状态显式 404（不静默返回空进度）")
    void ac86_unknownUpload_returnsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/imports/upload/{uploadId}/status", "not-exists"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }
}
