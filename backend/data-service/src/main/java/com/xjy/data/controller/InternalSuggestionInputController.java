package com.xjy.data.controller;

import com.xjy.data.model.SuggestionInputVO;
import com.xjy.data.service.SuggestionInputService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（OpenFeign，不经网关）：建议生成分析输入。
 * 返回原始 VO（非 Result 包装），供 ai-service 消费 suggestion-task 时读取。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@RestController
@RequestMapping("/internal/data")
public class InternalSuggestionInputController {

    private final SuggestionInputService suggestionInputService;

    public InternalSuggestionInputController(SuggestionInputService suggestionInputService) {
        this.suggestionInputService = suggestionInputService;
    }

    @GetMapping("/suggestion-input")
    public SuggestionInputVO suggestionInput(@RequestParam String periodType,
                                             @RequestParam String periodValue) {
        return suggestionInputService.input(periodType, periodValue);
    }
}
