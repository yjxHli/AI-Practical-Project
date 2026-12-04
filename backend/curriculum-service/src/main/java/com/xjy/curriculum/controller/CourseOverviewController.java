package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.CourseOverviewVO;
import com.xjy.curriculum.service.CourseOverviewService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 课程体系概览接口：指标卡 + 知识图谱覆盖率（OPEN-07 口径）。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 `/course-systems/{id}/overview`。
 */
@RestController
@RequestMapping("/api/v1/course-systems")
public class CourseOverviewController {

    private final CourseOverviewService courseOverviewService;

    public CourseOverviewController(CourseOverviewService courseOverviewService) {
        this.courseOverviewService = courseOverviewService;
    }

    @GetMapping("/{systemId}/overview")
    public Result<CourseOverviewVO> overview(@PathVariable long systemId) {
        return Result.success(courseOverviewService.overview(systemId));
    }
}
