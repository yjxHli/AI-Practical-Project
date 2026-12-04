package com.xjy.curriculum.service;

import com.xjy.curriculum.client.CourseSuggestionClient;
import com.xjy.curriculum.mapper.UpdateHintMapper;
import com.xjy.curriculum.model.CourseUpdateSuggestionCommand;
import com.xjy.curriculum.model.SuggestionCreatedVO;
import com.xjy.curriculum.model.UpdateHintEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * 课程更新提示转建议：按已存 update_hint 组装命令，经 data-service 生成"课程内容"类建议。
 * 提示不存在 404；建议服务不可用 503（不静默降级）；课程数据零写入（INV-05）。
 * Implements: spec.md#REQ-54、AC-54、INV-05；plan.md#3.2 `/course-updates/prompts/{stdTagRef}/to-suggestion`（v3.42.0）。
 */
@Service
public class CourseUpdateSuggestionService {

    private final UpdateHintMapper updateHintMapper;
    private final CourseSuggestionClient courseSuggestionClient;

    public CourseUpdateSuggestionService(UpdateHintMapper updateHintMapper,
                                         CourseSuggestionClient courseSuggestionClient) {
        this.updateHintMapper = updateHintMapper;
        this.courseSuggestionClient = courseSuggestionClient;
    }

    public SuggestionCreatedVO create(String stdTagRef) {
        String ref = requireText(stdTagRef);
        UpdateHintEntity hint = updateHintMapper.findByTagRef(ref);
        if (hint == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程更新提示不存在: " + ref);
        }
        CourseUpdateSuggestionCommand command = new CourseUpdateSuggestionCommand(
                hint.getStdTagRef(), hint.getSkillName(), hint.getGrowthRate(),
                hint.getCourseCoverage(), hint.getSuggestionText(), hint.isHighPriority());
        try {
            return courseSuggestionClient.create(command);
        } catch (Exception ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "建议生成服务暂不可用：" + ex.getMessage());
        }
    }

    private static String requireText(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "标签引用不能为空");
        }
        return value.trim();
    }
}
