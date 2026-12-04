package com.xjy.curriculum.controller;

import com.xjy.context.UserContext;
import com.xjy.curriculum.model.CourseSystemCommand;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.service.CourseSystemService;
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
 * 课程体系维护接口：新建（空目录+版本变更记录）、列表筛选、查看与维护。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 `/api/v1/course-systems`。
 */
@RestController
@RequestMapping("/api/v1/course-systems")
public class CourseSystemController {

    private final CourseSystemService courseSystemService;

    public CourseSystemController(CourseSystemService courseSystemService) {
        this.courseSystemService = courseSystemService;
    }

    @PostMapping
    public Result<CourseSystemVO> create(@RequestBody CourseSystemCommand command) {
        return Result.success(courseSystemService.create(command, operator()));
    }

    /** 按学年+版本筛选切换查看（AC-21）。 */
    @GetMapping
    public Result<PageVO<CourseSystemVO>> list(
        @RequestParam(required = false) String academicYear,
        @RequestParam(required = false) String versionNo,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size) {
        return Result.success(courseSystemService.list(academicYear, versionNo, page, size));
    }

    @GetMapping("/{id}")
    public Result<CourseSystemVO> get(@PathVariable long id) {
        return Result.success(courseSystemService.get(id));
    }

    @PutMapping("/{id}")
    public Result<CourseSystemVO> update(@PathVariable long id,
                                         @RequestBody CourseSystemCommand command) {
        return Result.success(courseSystemService.update(id, command, operator()));
    }

    private static String operator() {
        UserContext.CurrentUser user = UserContext.current();
        return user == null ? "system" : String.valueOf(user.userId());
    }
}
