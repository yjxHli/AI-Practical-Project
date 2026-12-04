package com.xjy.data.controller;

import com.xjy.data.model.CourseUpdateSuggestionCmd;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.service.CourseUpdateSuggestionService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内部接口（OpenFeign，不经网关）：课程更新提示转建议。
 * 返回原始 VO（非 Result 包装），与 curriculum-service 课程侧客户端契约一致。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/suggestions/from-course-update`（v3.42.0）。
 */
@RestController
@RequestMapping("/internal/data")
public class InternalCourseUpdateSuggestionController {

    private final CourseUpdateSuggestionService courseUpdateSuggestionService;

    public InternalCourseUpdateSuggestionController(
            CourseUpdateSuggestionService courseUpdateSuggestionService) {
        this.courseUpdateSuggestionService = courseUpdateSuggestionService;
    }

    @PostMapping("/suggestions/from-course-update")
    public SuggestionItemVO create(@RequestBody CourseUpdateSuggestionCmd command) {
        return courseUpdateSuggestionService.create(command);
    }
}
