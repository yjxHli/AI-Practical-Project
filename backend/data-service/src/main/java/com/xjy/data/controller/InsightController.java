package com.xjy.data.controller;

import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.service.InsightSuggestionService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 关联洞察转建议：将技能-岗位关联洞察一键转为知识技能点类专业调整建议。
 * Implements: spec.md#REQ-44、AC-45；plan.md#3.2 `/api/v1/analysis/insights/{id}/to-suggestion`（v3.38.0）。
 */
@RestController
@RequestMapping("/api/v1/analysis")
public class InsightController {

    private final InsightSuggestionService insightSuggestionService;

    public InsightController(InsightSuggestionService insightSuggestionService) {
        this.insightSuggestionService = insightSuggestionService;
    }

    @PostMapping("/insights/{id}/to-suggestion")
    public Result<SuggestionItemVO> toSuggestion(@PathVariable String id) {
        return Result.success(insightSuggestionService.toSuggestion(id));
    }
}
