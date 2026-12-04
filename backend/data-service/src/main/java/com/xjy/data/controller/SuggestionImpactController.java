package com.xjy.data.controller;

import com.xjy.data.model.ImpactVO;
import com.xjy.data.service.SuggestionImpactService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 调整影响评估（方案 B）：“查看汇总”跳转 /reports。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/suggestions/impact`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionImpactController {

    private final SuggestionImpactService suggestionImpactService;

    public SuggestionImpactController(SuggestionImpactService suggestionImpactService) {
        this.suggestionImpactService = suggestionImpactService;
    }

    @GetMapping("/impact")
    public Result<ImpactVO> impact() {
        return Result.success(suggestionImpactService.impact());
    }
}
