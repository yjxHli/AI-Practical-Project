package com.xjy.curriculum.controller;

import com.xjy.context.UserContext;
import com.xjy.curriculum.model.CourseCommand;
import com.xjy.curriculum.model.CourseVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.service.CourseService;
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
 * 课程维护接口：课程体系下新建/列表（目录分组+搜索），课程直接维护生效。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/course-systems/{id}/courses`、`/courses/{cid}`。
 */
@RestController
@RequestMapping("/api/v1")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @PostMapping("/course-systems/{systemId}/courses")
    public Result<CourseVO> create(@PathVariable long systemId,
                                   @RequestBody CourseCommand command) {
        return Result.success(courseService.create(systemId, command, operator()));
    }

    @GetMapping("/course-systems/{systemId}/courses")
    public Result<PageVO<CourseVO>> list(
        @PathVariable long systemId,
        @RequestParam(required = false) String catalog,
        @RequestParam(required = false) String keyword,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "20") int size) {
        return Result.success(courseService.list(systemId, catalog, keyword, page, size));
    }

    @PutMapping("/courses/{courseId}")
    public Result<CourseVO> update(@PathVariable long courseId,
                                   @RequestBody CourseCommand command) {
        return Result.success(courseService.update(courseId, command, operator()));
    }

    private static String operator() {
        UserContext.CurrentUser user = UserContext.current();
        return user == null ? "system" : String.valueOf(user.userId());
    }
}
