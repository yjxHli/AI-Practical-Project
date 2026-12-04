package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseImpactMapper;
import com.xjy.curriculum.model.CourseImpactFactsVO;
import com.xjy.curriculum.model.CourseSystemRef;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T219：课程侧影响事实测试（AC-50 方案 B）。
 * 最近课程体系 + 课程总数/技能点对齐课程数/附件数/资源完备课程数；未配置体系 404。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/internal/course/impact-facts`。
 */
@DisplayName("CourseImpactService 影响事实（AC-50）")
class CourseImpactServiceTest {

    private final CourseImpactMapper mapper = mock(CourseImpactMapper.class);
    private CourseImpactService service;

    @BeforeEach
    void setUp() {
        service = new CourseImpactService(mapper);
    }

    @Test
    @DisplayName("AC-50 影响事实：课程/对齐/资源计数取自最近体系")
    void ac50_collectsFacts() {
        when(mapper.findLatestSystem()).thenReturn(new CourseSystemRef(1L, "2026-2027", "V1"));
        when(mapper.countCourses(1L)).thenReturn(10L);
        when(mapper.countCoursesWithSkillPoint(1L)).thenReturn(6L);
        when(mapper.countAttachments(1L)).thenReturn(3L);
        when(mapper.countCoursesWithAttachment(1L)).thenReturn(2L);

        CourseImpactFactsVO facts = service.impactFacts();

        assertThat(facts.courseSystemId()).isEqualTo(1L);
        assertThat(facts.academicYear()).isEqualTo("2026-2027");
        assertThat(facts.courseTotal()).isEqualTo(10L);
        assertThat(facts.coursesWithSkillPoint()).isEqualTo(6L);
        assertThat(facts.attachmentTotal()).isEqualTo(3L);
        assertThat(facts.coursesWithAttachment()).isEqualTo(2L);
    }

    @Test
    @DisplayName("AC-50 未配置课程体系：显式 404")
    void ac50_noSystemIs404() {
        when(mapper.findLatestSystem()).thenReturn(null);

        assertThatThrownBy(() -> service.impactFacts())
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
