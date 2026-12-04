package com.xjy.data.controller;

import com.xjy.data.service.TaggingRetryService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 打标失败重试接口（仅转发，不含业务规则）。
 * Implements: plan.md#3.2 POST /api/v1/imports/tasks/{id}/ai-tagging/retry；spec.md#REQ-56、AC-57。
 */
@RestController
@RequestMapping("/api/v1/imports/tasks")
public class TaggingRetryController {

    private final TaggingRetryService taggingRetryService;

    public TaggingRetryController(TaggingRetryService taggingRetryService) {
        this.taggingRetryService = taggingRetryService;
    }

    @PostMapping("/{id}/ai-tagging/retry")
    public Result<Void> retry(@PathVariable long id) {
        taggingRetryService.retry(id);
        return Result.success(null);
    }
}
