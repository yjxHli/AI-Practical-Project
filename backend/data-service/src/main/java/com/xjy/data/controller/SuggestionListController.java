package com.xjy.data.controller;

import com.xjy.data.model.SuggestionListVO;
import com.xjy.data.service.SuggestionListService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业调整建议清单：统计卡 + 类型 Tab/状态筛选（加载全部）。
 * Implements: spec.md#REQ-47、AC-47；plan.md#3.2 `/api/v1/suggestions`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionListController {

    private final SuggestionListService suggestionListService;

    public SuggestionListController(SuggestionListService suggestionListService) {
        this.suggestionListService = suggestionListService;
    }

    @GetMapping
    public Result<SuggestionListVO> list(@RequestParam(required = false) String type,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) Long reportId) {
        return Result.success(suggestionListService.list(type, status, reportId));
    }
}
