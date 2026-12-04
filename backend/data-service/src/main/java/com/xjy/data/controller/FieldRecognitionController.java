package com.xjy.data.controller;

import com.xjy.data.model.FieldRecognitionVO;
import com.xjy.data.service.FieldRecognitionService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 字段识别说明接口。
 * Implements: spec.md#REQ-71、AC-82；plan.md#3.2 /api/v1/imports/field-recognition。
 */
@RestController
@RequestMapping("/api/v1/imports")
public class FieldRecognitionController {

    private final FieldRecognitionService fieldRecognitionService;

    public FieldRecognitionController(FieldRecognitionService fieldRecognitionService) {
        this.fieldRecognitionService = fieldRecognitionService;
    }

    @GetMapping("/field-recognition")
    public Result<FieldRecognitionVO> fieldRecognition() {
        return Result.success(fieldRecognitionService.recognition());
    }
}
