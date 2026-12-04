package com.xjy.data.controller;

import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.PendingAcceptCommand;
import com.xjy.data.model.PendingItemVO;
import com.xjy.data.service.TagPendingService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签待处理事项接口（列表 / 采纳同义词合并建议→合并流程，仅转发）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/pending-items。
 */
@RestController
@RequestMapping("/api/v1/skill-tags/pending-items")
public class TagPendingController {

    private final TagPendingService tagPendingService;

    public TagPendingController(TagPendingService tagPendingService) {
        this.tagPendingService = tagPendingService;
    }

    @GetMapping
    public Result<List<PendingItemVO>> list() {
        return Result.success(tagPendingService.listPendingItems());
    }

    @PostMapping("/{id}/accept")
    public Result<MergeResultVO> accept(@PathVariable long id,
                                        @RequestBody PendingAcceptCommand command,
                                        @RequestHeader(value = "X-User-Id", required = false)
                                        String operator) {
        return Result.success(tagPendingService.acceptSynonymMerge(id,
                command == null ? null : command.keepTagId(), operator));
    }
}
