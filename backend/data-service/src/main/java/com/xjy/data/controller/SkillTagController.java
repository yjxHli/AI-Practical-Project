package com.xjy.data.controller;

import com.xjy.data.model.PageVO;
import com.xjy.data.model.SkillTagCommand;
import com.xjy.data.model.SkillTagVO;
import com.xjy.data.service.SkillTagService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 标准技能标签维护接口（列表/新增/修改，仅转发不含业务规则）。
 * Implements: spec.md#REQ-07、AC-08；plan.md#3.2 /api/v1/skill-tags。
 */
@RestController
@RequestMapping("/api/v1/skill-tags")
public class SkillTagController {

    private final SkillTagService skillTagService;

    public SkillTagController(SkillTagService skillTagService) {
        this.skillTagService = skillTagService;
    }

    @GetMapping
    public Result<PageVO<SkillTagVO>> list(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String category,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String tagType,
                                           @RequestParam(defaultValue = "1") int page,
                                           @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(skillTagService.list(keyword, category, status, tagType, page, pageSize));
    }

    @PostMapping
    public Result<SkillTagVO> create(@RequestBody SkillTagCommand command) {
        return Result.success(skillTagService.create(command));
    }

    @PutMapping("/{id}")
    public Result<SkillTagVO> update(@PathVariable long id, @RequestBody SkillTagCommand command) {
        return Result.success(skillTagService.update(id, command));
    }
}
