package com.xjy.data.service;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.mapper.SuggestionInputMapper;
import com.xjy.data.model.SkillSnapshotVO;
import com.xjy.data.model.SuggestionInputVO;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T209：建议分析输入装配测试（AC-25）。
 * 样本量按周期有效职位；技能需求/岗位族需求/课程快照聚合；课程快照不可用显式 503。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@DisplayName("SuggestionInputService 分析输入（AC-25）")
class SuggestionInputServiceTest {

    private final StatsMapper statsMapper = mock(StatsMapper.class);
    private final SuggestionInputMapper inputMapper = mock(SuggestionInputMapper.class);
    private final CourseClient courseClient = mock(CourseClient.class);
    private SuggestionInputService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionInputService(statsMapper, inputMapper, courseClient);
    }

    @Test
    @DisplayName("AC-25 季度输入：样本量/技能需求/课程快照/岗位族需求齐备")
    void ac25_assemblesInput() {
        when(statsMapper.countJobs(any())).thenReturn(15L);
        when(inputMapper.listHotSkills(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)))
                .thenReturn(List.of(new SuggestionInputVO.HotSkillFact(1L, "Java", 10L)));
        when(inputMapper.listFamilyDemands(LocalDate.of(2026, 7, 1), LocalDate.of(2026, 9, 30)))
                .thenReturn(List.of(new SuggestionInputVO.FamilyDemandFact("SOFTWARE_RD", 15L)));
        when(courseClient.skillSnapshot()).thenReturn(new SkillSnapshotVO(List.of(2L)));

        SuggestionInputVO input = service.input("QUARTER", "2026Q3");

        assertThat(input.sampleSize()).isEqualTo(15L);
        assertThat(input.hotSkills()).hasSize(1);
        assertThat(input.hotSkills().get(0).tagName()).isEqualTo("Java");
        assertThat(input.courseTagIds()).containsExactly(2L);
        assertThat(input.familyDemands().get(0).jobFamily()).isEqualTo("SOFTWARE_RD");
        ArgumentCaptor<StatsCriteria> criteria = ArgumentCaptor.forClass(StatsCriteria.class);
        org.mockito.Mockito.verify(statsMapper).countJobs(criteria.capture());
        assertThat(criteria.getValue().scope()).isEqualTo(Scope.EFFECTIVE_JOB);
        assertThat(criteria.getValue().start()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(criteria.getValue().end()).isEqualTo(LocalDate.of(2026, 9, 30));
    }

    @Test
    @DisplayName("AC-25 课程技能快照不可用：显式 503，不返回空集合")
    void ac25_snapshotUnavailableIs503() {
        when(statsMapper.countJobs(any())).thenReturn(15L);
        when(courseClient.skillSnapshot()).thenThrow(new IllegalStateException("curriculum down"));

        assertThatThrownBy(() -> service.input("QUARTER", "2026Q3"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);

        org.mockito.Mockito.doReturn(new SkillSnapshotVO(null)).when(courseClient).skillSnapshot();
        assertThatThrownBy(() -> service.input("QUARTER", "2026Q3"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }

    @Test
    @DisplayName("AC-25 周期非法：显式 400")
    void ac25_invalidPeriodRejected() {
        assertThatThrownBy(() -> service.input("MONTH", "2026-01"))
                .isInstanceOf(ApiException.class);
    }
}
