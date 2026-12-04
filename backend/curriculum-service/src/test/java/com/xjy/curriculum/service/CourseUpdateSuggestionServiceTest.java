package com.xjy.curriculum.service;

import com.xjy.curriculum.client.CourseSuggestionClient;
import com.xjy.curriculum.mapper.UpdateHintMapper;
import com.xjy.curriculum.model.CourseUpdateSuggestionCommand;
import com.xjy.curriculum.model.SuggestionCreatedVO;
import com.xjy.curriculum.model.UpdateHintEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T317：课程侧更新提示转建议测试（AC-54）。
 * 按已存 update_hint 组装命令调用 data-service 内部接口；提示不存在 404、依赖不可用 503。
 * Implements: spec.md#REQ-54、AC-54、INV-05；plan.md#3.2 `/course-updates/prompts/{stdTagRef}/to-suggestion`（v3.42.0）。
 */
@DisplayName("CourseUpdateSuggestionService 更新提示转建议（AC-54）")
class CourseUpdateSuggestionServiceTest {

    private final UpdateHintMapper updateHintMapper = mock(UpdateHintMapper.class);
    private final CourseSuggestionClient courseSuggestionClient = mock(CourseSuggestionClient.class);
    private CourseUpdateSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new CourseUpdateSuggestionService(updateHintMapper, courseSuggestionClient);
    }

    private static UpdateHintEntity hint() {
        UpdateHintEntity entity = new UpdateHintEntity();
        entity.setStdTagRef("E2ECovered");
        entity.setSkillName("E2ECovered");
        entity.setGrowthRate(100.0);
        entity.setCourseCoverage("课程补强");
        entity.setSuggestionText("课程已覆盖但岗位需求上升，建议补强课程内容");
        entity.setPendingUpdate(true);
        entity.setHighPriority(true);
        return entity;
    }

    @Test
    @DisplayName("AC-54 按已存提示生成课程内容建议并返回建议编号")
    void ac54_generateSuggestionFromStoredPrompt() {
        when(updateHintMapper.findByTagRef("E2ECovered")).thenReturn(hint());
        when(courseSuggestionClient.create(any())).thenReturn(new SuggestionCreatedVO(
                88L, "ADJ-20261201-001", "课程内容", "高",
                "课程内容更新（E2ECovered）：课程已覆盖但岗位需求上升，建议补强课程内容", "待确认"));

        SuggestionCreatedVO created = service.create("E2ECovered");

        ArgumentCaptor<CourseUpdateSuggestionCommand> captor =
                ArgumentCaptor.forClass(CourseUpdateSuggestionCommand.class);
        verify(courseSuggestionClient).create(captor.capture());
        CourseUpdateSuggestionCommand sent = captor.getValue();
        assertThat(sent.stdTagRef()).isEqualTo("E2ECovered");
        assertThat(sent.skillName()).isEqualTo("E2ECovered");
        assertThat(sent.growthRate()).isEqualTo(100.0);
        assertThat(sent.courseCoverage()).isEqualTo("课程补强");
        assertThat(sent.suggestionText()).contains("建议补强课程内容");
        assertThat(sent.highPriority()).isTrue();
        assertThat(created.adjNo()).isEqualTo("ADJ-20261201-001");
        assertThat(created.type()).isEqualTo("课程内容");
    }

    @Test
    @DisplayName("AC-54 更新提示不存在显式 404 且不调用建议服务")
    void ac54_missingPromptNotFound() {
        when(updateHintMapper.findByTagRef("E2EMissing")).thenReturn(null);

        assertThatThrownBy(() -> service.create("E2EMissing"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(courseSuggestionClient, never()).create(any());
    }

    @Test
    @DisplayName("AC-54 标签引用为空显式 400")
    void ac54_blankTagRefRejected() {
        assertThatThrownBy(() -> service.create(" "))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(courseSuggestionClient, never()).create(any());
    }

    @Test
    @DisplayName("AC-54 建议服务不可用显式 503")
    void ac54_suggestionServiceUnavailable() {
        when(updateHintMapper.findByTagRef("E2ECovered")).thenReturn(hint());
        when(courseSuggestionClient.create(any())).thenThrow(new RuntimeException("connect timed out"));

        assertThatThrownBy(() -> service.create("E2ECovered"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
