package com.xjy.curriculum.client;

import com.xjy.curriculum.model.CourseUpdateSuggestionCommand;
import com.xjy.curriculum.model.SuggestionCreatedVO;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * data-service 内部建议接口客户端（OpenFeign，不经网关）：课程更新提示转建议。
 * 调用失败由调用方显式转 503（UH-17/INV-07），不静默降级。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/suggestions/from-course-update`（v3.42.0）。
 */
@FeignClient(name = "data-service", contextId = "courseSuggestionClient")
public interface CourseSuggestionClient {

    @PostMapping("/internal/data/suggestions/from-course-update")
    SuggestionCreatedVO create(@RequestBody CourseUpdateSuggestionCommand command);
}
