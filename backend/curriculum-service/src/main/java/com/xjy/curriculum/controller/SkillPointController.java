package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.SkillPointCommand;
import com.xjy.curriculum.model.SkillPointVO;
import com.xjy.curriculum.service.SkillPointService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 知识技能点维护接口：课程下新建/列表，技能点维护（关联标签即入知识图谱）。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 `/courses/{cid}/skill-points`、`/skill-points/{sid}`。
 */
@RestController
@RequestMapping("/api/v1")
public class SkillPointController {

    private final SkillPointService skillPointService;

    public SkillPointController(SkillPointService skillPointService) {
        this.skillPointService = skillPointService;
    }

    @PostMapping("/courses/{courseId}/skill-points")
    public Result<SkillPointVO> create(@PathVariable long courseId,
                                       @RequestBody SkillPointCommand command) {
        return Result.success(skillPointService.create(courseId, command));
    }

    @GetMapping("/courses/{courseId}/skill-points")
    public Result<List<SkillPointVO>> list(@PathVariable long courseId) {
        return Result.success(skillPointService.list(courseId));
    }

    @PutMapping("/skill-points/{skillPointId}")
    public Result<SkillPointVO> update(@PathVariable long skillPointId,
                                       @RequestBody SkillPointCommand command) {
        return Result.success(skillPointService.update(skillPointId, command));
    }
}
