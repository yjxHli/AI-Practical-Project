package com.xjy.data.controller;

import com.xjy.data.model.ImportTaskVO;
import com.xjy.data.model.ImportUploadInitCommand;
import com.xjy.data.model.ImportUploadInitVO;
import com.xjy.data.model.ImportUploadStatusVO;
import com.xjy.data.service.ImportUploadService;
import com.xjy.web.Result;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

/**
 * 分片上传接口：初始化、上传分片、断点查询、合并。
 * Implements: plan.md#3.2 /api/v1/imports/upload/**；spec.md#REQ-03、NFR-07、NFR-08、AC-86。
 */
@RestController
@RequestMapping("/api/v1/imports/upload")
public class ImportUploadController {

    private final ImportUploadService importUploadService;

    public ImportUploadController(ImportUploadService importUploadService) {
        this.importUploadService = importUploadService;
    }

    @PostMapping("/init")
    public Result<ImportUploadInitVO> init(@RequestBody ImportUploadInitCommand command) {
        return Result.success(importUploadService.init(command));
    }

    @PutMapping(value = "/chunk", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Result<ImportUploadStatusVO> uploadChunk(@RequestParam("uploadId") String uploadId,
                                                    @RequestParam("seq") int seq,
                                                    @RequestParam("file") MultipartFile file) throws IOException {
        return Result.success(importUploadService.uploadChunk(uploadId, seq, file.getBytes()));
    }

    @GetMapping("/{uploadId}/status")
    public Result<ImportUploadStatusVO> status(@PathVariable String uploadId) {
        return Result.success(importUploadService.status(uploadId));
    }

    @PostMapping("/{uploadId}/complete")
    public Result<ImportTaskVO> complete(@PathVariable String uploadId) {
        return Result.success(importUploadService.complete(uploadId));
    }
}
