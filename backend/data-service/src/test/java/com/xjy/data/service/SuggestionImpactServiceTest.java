package com.xjy.data.service;

import com.xjy.data.client.CourseClient;
import com.xjy.data.model.CourseImpactFactsVO;
import com.xjy.data.model.ImpactVO;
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
 * T219：调整影响评估服务测试（AC-50，方案 B）。
 * 可计算指标：影响课程数/新增资源数/技能点对齐度/资源完备度；“查看汇总”跳转 /reports；
 * 覆盖学生数/参与教师数显式 null；课程事实不可用 503。
 * Implements: spec.md#REQ-50、AC-50；plan.md#3.2 `/suggestions/impact`。
 */
@DisplayName("SuggestionImpactService 影响评估（AC-50）")
class SuggestionImpactServiceTest {

    private final CourseClient courseClient = mock(CourseClient.class);
    private SuggestionImpactService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionImpactService(courseClient);
    }

    @Test
    @DisplayName("AC-50 影响课程/新增资源数量与对齐度进度可计算；学生/教师显式 null")
    void ac50_computableMetrics() {
        when(courseClient.impactFacts()).thenReturn(new CourseImpactFactsVO(1L,
                "2026-2027", "V1", 10L, 6L, 3L, 2L));

        ImpactVO impact = service.impact();

        assertThat(impact.affectedCourseCount()).isEqualTo(10L);
        assertThat(impact.newResourceCount()).isEqualTo(3L);
        assertThat(impact.skillPointAlignmentPercent()).isEqualByComparingTo("60.0");
        assertThat(impact.resourceCompletenessPercent()).isEqualByComparingTo("20.0");
        assertThat(impact.coveredStudentCount()).isNull();
        assertThat(impact.participatingTeacherCount()).isNull();
        assertThat(impact.summaryPath()).isEqualTo("/reports");
    }

    @Test
    @DisplayName("AC-50 课程总数为 0：对齐度/完备度为 null（不可计算）")
    void ac50_zeroCoursesYieldsNullPercent() {
        when(courseClient.impactFacts()).thenReturn(new CourseImpactFactsVO(1L,
                "2026-2027", "V1", 0L, 0L, 0L, 0L));

        ImpactVO impact = service.impact();

        assertThat(impact.skillPointAlignmentPercent()).isNull();
        assertThat(impact.resourceCompletenessPercent()).isNull();
    }

    @Test
    @DisplayName("UH-17 课程事实不可用：显式 503")
    void uh17_courseFactsUnavailableIs503() {
        when(courseClient.impactFacts()).thenThrow(new IllegalStateException("curriculum down"));

        assertThatThrownBy(() -> service.impact())
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }
}
