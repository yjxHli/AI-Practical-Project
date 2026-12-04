package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.StagingRecordVO;
import com.xjy.data.service.AbnormalRecordService;
import com.xjy.web.Result;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;

/**
 * 异常记录接口：抽样查看（默认 JSON）与 CSV 导出（export=true 文件流）；仅含临时表废弃/异常数据。
 * Implements: spec.md#REQ-05、INV-08；plan.md#3.2 /imports/tasks/{id}/abnormal-records。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class AbnormalRecordController {

    private static final MediaType TEXT_CSV_UTF8 =
            new MediaType("text", "csv", StandardCharsets.UTF_8);

    private final AbnormalRecordService abnormalRecordService;

    public AbnormalRecordController(AbnormalRecordService abnormalRecordService) {
        this.abnormalRecordService = abnormalRecordService;
    }

    @GetMapping("/{id}/abnormal-records")
    public ResponseEntity<?> abnormalRecords(@PathVariable long id,
                                             @RequestParam(name = "sampleSize", defaultValue = "20") int sampleSize,
                                             @RequestParam(name = "export", defaultValue = "false") boolean export) {
        if (export) {
            AbnormalRecordService.ExportFile file = abnormalRecordService.export(id);
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION,
                            "attachment; filename=\"" + file.fileName() + "\"")
                    .contentType(TEXT_CSV_UTF8)
                    .body(file.content());
        }
        PageVO<StagingRecordVO> page = abnormalRecordService.page(id, sampleSize);
        return ResponseEntity.ok(Result.success(page));
    }
}
