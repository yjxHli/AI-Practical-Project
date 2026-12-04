package com.xjy.data.controller;

import com.xjy.data.model.EvidenceVO;
import com.xjy.data.service.SuggestionEvidenceService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 建议依据查看：依据说明与数据依据；数据标签/置信度如已补充则展示。
 * Implements: spec.md#REQ-48、AC-48；plan.md#3.2 `/suggestions/{id}/evidence`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionEvidenceController {

    private final SuggestionEvidenceService suggestionEvidenceService;

    public SuggestionEvidenceController(SuggestionEvidenceService suggestionEvidenceService) {
        this.suggestionEvidenceService = suggestionEvidenceService;
    }

    @GetMapping("/{id}/evidence")
    public Result<EvidenceVO> evidence(@PathVariable long id) {
        return Result.success(suggestionEvidenceService.evidence(id));
    }
}
