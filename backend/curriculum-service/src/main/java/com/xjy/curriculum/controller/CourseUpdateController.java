package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.SuggestionCreatedVO;
import com.xjy.curriculum.model.TagSyncOptionVO;
import com.xjy.curriculum.model.TagSyncResultVO;
import com.xjy.curriculum.model.UpdatePromptVO;
import com.xjy.curriculum.service.CourseUpdateSuggestionService;
import com.xjy.curriculum.service.IndustryTagSyncService;
import com.xjy.curriculum.service.UpdatePromptService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 课程更新域接口：同步产业技能标签、技能变化对课程更新提示、按提示生成专业调整建议。
 * Implements: spec.md#REQ-53、REQ-54、AC-53、AC-54；plan.md#3.2 `/course-updates/**`。
 */
@RestController
@RequestMapping("/api/v1/course-updates")
public class CourseUpdateController {

    private final IndustryTagSyncService industryTagSyncService;
    private final UpdatePromptService updatePromptService;
    private final CourseUpdateSuggestionService courseUpdateSuggestionService;

    public CourseUpdateController(IndustryTagSyncService industryTagSyncService,
                                  UpdatePromptService updatePromptService,
                                  CourseUpdateSuggestionService courseUpdateSuggestionService) {
        this.industryTagSyncService = industryTagSyncService;
        this.updatePromptService = updatePromptService;
        this.courseUpdateSuggestionService = courseUpdateSuggestionService;
    }

    @PostMapping("/tag-sync")
    public Result<TagSyncResultVO> syncTags() {
        return Result.success(industryTagSyncService.sync());
    }

    /** 只读返回已持久化的更新提示（不重建）；重建走 POST /prompts/rebuild。 */
    @GetMapping("/prompts")
    public Result<List<UpdatePromptVO>> prompts() {
        return Result.success(updatePromptService.storedPrompts());
    }

    /** 全量重建更新提示（显式触发，供数据刷新后使用）。 */
    @PostMapping("/prompts/rebuild")
    public Result<List<UpdatePromptVO>> rebuildPrompts() {
        return Result.success(updatePromptService.prompts());
    }

    @GetMapping("/tags")
    public Result<List<TagSyncOptionVO>> tags(
            @RequestParam(required = false) String kind) {
        return Result.success(industryTagSyncService.listOptions(kind));
    }

    @PostMapping("/prompts/{stdTagRef}/to-suggestion")
    public Result<SuggestionCreatedVO> toSuggestion(@PathVariable String stdTagRef) {
        return Result.success(courseUpdateSuggestionService.create(stdTagRef));
    }
}
