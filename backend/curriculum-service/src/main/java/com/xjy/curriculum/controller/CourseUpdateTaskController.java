package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseUpdateTaskCommand;
import com.xjy.curriculum.model.CourseUpdateTaskVO;
import com.xjy.curriculum.service.CourseUpdateTaskService;
import com.xjy.web.Result;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程更新任务接口：课程下创建/列表。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{id}/update-tasks`。
 */
@RestController
@RequestMapping("/api/v1")
public class CourseUpdateTaskController {

    private final CourseUpdateTaskService taskService;

    public CourseUpdateTaskController(CourseUpdateTaskService taskService) {
        this.taskService = taskService;
    }

    @PostMapping("/courses/{courseId}/update-tasks")
    public Result<CourseUpdateTaskVO> create(@PathVariable long courseId,
                                             @RequestBody CourseUpdateTaskCommand command) {
        return Result.success(taskService.create(courseId, command));
    }

    @GetMapping("/courses/{courseId}/update-tasks")
    public Result<List<CourseUpdateTaskVO>> list(@PathVariable long courseId) {
        return Result.success(taskService.list(courseId));
    }
}
