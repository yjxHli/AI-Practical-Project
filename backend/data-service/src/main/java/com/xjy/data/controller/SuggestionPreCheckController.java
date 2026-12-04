package com.xjy.data.controller;

import com.xjy.data.model.EstimateVO;
import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.service.SuggestionPreCheckService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 专业调整建议生成前预估接口：预计条数/耗时/样本量（仅转发，不含业务规则）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`。
 */
@RestController
@RequestMapping("/api/v1/suggestions")
public class SuggestionPreCheckController {

    private final SuggestionPreCheckService suggestionPreCheckService;

    public SuggestionPreCheckController(SuggestionPreCheckService suggestionPreCheckService) {
        this.suggestionPreCheckService = suggestionPreCheckService;
    }

    @PostMapping("/pre-check")
    public Result<EstimateVO> preCheck(@RequestBody SuggestionGenCmd command) {
        return Result.success(suggestionPreCheckService.preCheck(command));
    }
}
