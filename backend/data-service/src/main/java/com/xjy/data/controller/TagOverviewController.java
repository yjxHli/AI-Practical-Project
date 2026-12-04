package com.xjy.data.controller;

import com.xjy.data.model.TagOverviewVO;
import com.xjy.data.model.TagVersionVO;
import com.xjy.data.service.TagOverviewService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签体系概览与版本记录接口（只读，仅转发）。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview、/{id}/versions。
 */
@RestController
@RequestMapping("/api/v1/skill-tags")
public class TagOverviewController {

    private final TagOverviewService tagOverviewService;

    public TagOverviewController(TagOverviewService tagOverviewService) {
        this.tagOverviewService = tagOverviewService;
    }

    @GetMapping("/overview")
    public Result<TagOverviewVO> overview() {
        return Result.success(tagOverviewService.overview());
    }

    @GetMapping("/{id}/versions")
    public Result<List<TagVersionVO>> versions(@PathVariable long id) {
        return Result.success(tagOverviewService.versions(id));
    }
}
