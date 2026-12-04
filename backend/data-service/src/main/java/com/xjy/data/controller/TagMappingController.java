package com.xjy.data.controller;

import com.xjy.data.model.TagMappingCommand;
import com.xjy.data.model.UnmappedTagVO;
import com.xjy.data.service.TagMappingService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 标签映射与校正接口（未映射列表 / 校正结果为准并留痕，仅转发）。
 * Implements: spec.md#REQ-08、AC-09、AC-10；plan.md#3.2。
 */
@RestController
@RequestMapping("/api/v1/skill-tags")
public class TagMappingController {

    private final TagMappingService tagMappingService;

    public TagMappingController(TagMappingService tagMappingService) {
        this.tagMappingService = tagMappingService;
    }

    @GetMapping("/unmapped")
    public Result<List<UnmappedTagVO>> listUnmapped() {
        return Result.success(tagMappingService.listUnmapped());
    }

    @PostMapping("/mappings/correct")
    public Result<Void> correct(@RequestBody TagMappingCommand command,
                                @RequestHeader(value = "X-User-Id", required = false)
                                String operator) {
        tagMappingService.correct(command, operator);
        return Result.success(null);
    }
}
