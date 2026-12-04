package com.xjy.data.controller;

import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.data.service.TagMergeService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标签合并接口（指定保留标签，映射统一指向保留标签并发布 tag-changed 事件，仅转发）。
 * Implements: spec.md#REQ-07、AC-67；plan.md#3.2 POST /api/v1/skill-tags/merge。
 */
@RestController
@RequestMapping("/api/v1/skill-tags")
public class TagMergeController {

    private final TagMergeService tagMergeService;

    public TagMergeController(TagMergeService tagMergeService) {
        this.tagMergeService = tagMergeService;
    }

    @PostMapping("/merge")
    public Result<MergeResultVO> merge(@RequestBody TagMergeCommand command,
                                       @RequestHeader(value = "X-User-Id", required = false)
                                       String operator) {
        return Result.success(tagMergeService.merge(command, operator));
    }
}
