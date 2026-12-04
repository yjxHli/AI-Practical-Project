package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.CourseUpdateSuggestionCmd;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T317：课程更新提示转建议测试（AC-54/INV-05）。
 * 生成"课程内容"类建议进入建议清单，不写课程数据；高优先级映射"高"、其余"中"；必填缺失显式 400。
 * Implements: spec.md#REQ-54、AC-54、INV-05；plan.md#3.2 `/internal/data/suggestions/from-course-update`（v3.42.0）。
 */
@DisplayName("CourseUpdateSuggestionService 课程更新提示转建议（AC-54/INV-05）")
class CourseUpdateSuggestionServiceTest {

    private static final Clock CLOCK =
            Clock.fixed(Instant.parse("2026-12-01T02:00:00Z"), ZoneOffset.UTC);

    private final SuggestionMapper suggestionMapper = mock(SuggestionMapper.class);
    private CourseUpdateSuggestionService service;

    @BeforeEach
    void setUp() {
        service = new CourseUpdateSuggestionService(suggestionMapper,
                new SuggestionItemAssembler(new ObjectMapper()), CLOCK);
        when(suggestionMapper.countByCodePrefix("ADJ-20261201-")).thenReturn(0L);
        when(suggestionMapper.insert(any())).thenAnswer(invocation -> {
            SuggestionEntity entity = invocation.getArgument(0);
            entity.setId(88L);
            return 1;
        });
    }

    private static CourseUpdateSuggestionCmd cmd(boolean highPriority) {
        return new CourseUpdateSuggestionCmd("E2ECovered", "E2ECovered", 100.0, "课程补强",
                "课程已覆盖但岗位需求上升，建议补强课程内容", highPriority);
    }

    @Test
    @DisplayName("AC-54 高优先级提示生成课程内容建议并进入建议清单（source_type=COURSE_UPDATE）")
    void ac54_highPriorityGeneratesCourseContentSuggestion() {
        SuggestionItemVO item = service.create(cmd(true));

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).insert(captor.capture());
        SuggestionEntity saved = captor.getValue();
        assertThat(saved.getSuggestionCode()).isEqualTo("ADJ-20261201-001");
        assertThat(saved.getSuggestionType()).isEqualTo("COURSE_CONTENT");
        assertThat(saved.getPriority()).isEqualTo("高");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
        assertThat(saved.getSourceType()).isEqualTo("COURSE_UPDATE");
        assertThat(saved.getVersion()).isEqualTo(1);
        assertThat(saved.getDescription()).contains("E2ECovered", "建议补强课程内容");
        assertThat(saved.getEvidenceSource()).contains("课程更新提示", "课程补强", "100.0");
        assertThat(saved.getDataTagsJson()).isEqualTo("[\"E2ECovered\"]");
        // 仅写建议表，无课程库写入路径（INV-05）
        verify(suggestionMapper).countByCodePrefix("ADJ-20261201-");
        assertThat(item.id()).isEqualTo(88L);
        assertThat(item.adjNo()).isEqualTo("ADJ-20261201-001");
        assertThat(item.type()).isEqualTo("课程内容");
        assertThat(item.status()).isEqualTo("待确认");
    }

    @Test
    @DisplayName("AC-54 非高优先级提示映射为“中”优先级")
    void ac54_nonHighPriorityMapsMedium() {
        service.create(cmd(false));

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).insert(captor.capture());
        assertThat(captor.getValue().getPriority()).isEqualTo("中");
    }

    @Test
    @DisplayName("AC-54 增长率不可计算时仍可生成建议，依据说明显式标注不可计算")
    void ac54_nullGrowthRateStillGenerates() {
        service.create(new CourseUpdateSuggestionCmd("E2ENull", "E2ENull", null, "维持现状",
                "上期无岗位数据导致增长率不可计算，建议持续观察", false));

        ArgumentCaptor<SuggestionEntity> captor = ArgumentCaptor.forClass(SuggestionEntity.class);
        verify(suggestionMapper).insert(captor.capture());
        assertThat(captor.getValue().getEvidenceSource()).contains("增长率不可计算");
    }

    @Test
    @DisplayName("AC-54 当日编号按已有建议数递增")
    void ac54_codeSequenceIncrements() {
        when(suggestionMapper.countByCodePrefix("ADJ-20261201-")).thenReturn(7L);

        SuggestionItemVO item = service.create(cmd(true));

        assertThat(item.adjNo()).isEqualTo("ADJ-20261201-008");
    }

    @Test
    @DisplayName("AC-54 必填字段缺失显式 400 且不写入建议表")
    void ac54_missingRequiredFieldRejected() {
        assertInvalid(new CourseUpdateSuggestionCmd("", "E2ECovered", 100.0, "课程补强", "建议", true));
        assertInvalid(new CourseUpdateSuggestionCmd("E2ECovered", " ", 100.0, "课程补强", "建议", true));
        assertInvalid(new CourseUpdateSuggestionCmd("E2ECovered", "E2ECovered", 100.0, "", "建议", true));
        assertInvalid(new CourseUpdateSuggestionCmd("E2ECovered", "E2ECovered", 100.0, "课程补强", " ", true));
        verify(suggestionMapper, never()).insert(any());
    }

    private void assertInvalid(CourseUpdateSuggestionCmd cmd) {
        assertThatThrownBy(() -> service.create(cmd))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }
}
