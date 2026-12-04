package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseOverviewMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CatalogCount;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.CourseOverviewVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T194：课程体系概览 Service 测试（AC-52）。
 * 课程总数及分类、技能点总数、待更新/高优先级、知识图谱覆盖率（OPEN-07）。
 * 覆盖方向/最近更新/本版新增因数据模型缺字段显式返回 null（方案 A）。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 `/course-systems/{id}/overview`。
 */
@DisplayName("CourseOverviewService 课程体系概览（AC-52）")
class CourseOverviewServiceTest {

    private CourseSystemMapper courseSystemMapper;
    private CourseOverviewMapper overviewMapper;
    private CourseOverviewService service;

    @BeforeEach
    void setUp() {
        courseSystemMapper = mock(CourseSystemMapper.class);
        overviewMapper = mock(CourseOverviewMapper.class);
        service = new CourseOverviewService(courseSystemMapper, overviewMapper);
        when(courseSystemMapper.findById(1L)).thenReturn(
                new CourseSystemVO(1L, "软件工程", "2025-2026", "V1", "首版"));
    }

    @Test
    @DisplayName("AC-52 概览指标与实际数据一致：分类课程、技能点、待更新与覆盖率 40.0%")
    void ac52_overviewAggregatesActualData() {
        when(overviewMapper.countCourses(1L)).thenReturn(4L);
        when(overviewMapper.countCoursesByCatalog(1L)).thenReturn(List.of(
                catalog("CORE", 3), catalog("PRACTICE", 1)));
        when(overviewMapper.countSkillPoints(1L)).thenReturn(5L);
        when(overviewMapper.countNewSkillPointsInVersion(1L)).thenReturn(2L);
        when(overviewMapper.countPendingUpdateHints()).thenReturn(4L);
        when(overviewMapper.countHighPriorityHints()).thenReturn(1L);
        when(overviewMapper.countIndustryTags()).thenReturn(10L);
        when(overviewMapper.countCoveredIndustryTags(1L)).thenReturn(4L);

        CourseOverviewVO vo = service.overview(1L);

        assertThat(vo.courseSystemId()).isEqualTo(1L);
        assertThat(vo.majorName()).isEqualTo("软件工程");
        assertThat(vo.academicYear()).isEqualTo("2025-2026");
        assertThat(vo.versionNo()).isEqualTo("V1");
        assertThat(vo.remark()).isEqualTo("首版");
        assertThat(vo.courseTotal()).isEqualTo(4L);
        assertThat(vo.skillPointTotal()).isEqualTo(5L);
        assertThat(vo.newSkillPointsInVersion()).isEqualTo(2L);
        assertThat(vo.pendingUpdateSkillPointCount()).isEqualTo(4L);
        assertThat(vo.highPriorityPendingCount()).isEqualTo(1L);
        assertThat(vo.coveredIndustryTagCount()).isEqualTo(4L);
        assertThat(vo.industryTagTotal()).isEqualTo(10L);
        assertThat(vo.knowledgeGraphCoveragePercent()).isEqualTo(40.0);
        assertThat(vo.coursesByCatalog())
                .extracting(CourseOverviewVO.CatalogCountVO::catalog,
                        CourseOverviewVO.CatalogCountVO::count)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("CORE", 3L),
                        org.assertj.core.groups.Tuple.tuple("DIRECTION", 0L),
                        org.assertj.core.groups.Tuple.tuple("PRACTICE", 1L));
    }

    @Test
    @DisplayName("AC-52 覆盖方向/最近更新显式返回 null；本版新增按 added_version 统计")
    void ac52_unavailableFieldsAreNull() {
        when(overviewMapper.countIndustryTags()).thenReturn(10L);
        when(overviewMapper.countNewSkillPointsInVersion(1L)).thenReturn(0L);

        CourseOverviewVO vo = service.overview(1L);

        assertThat(vo.coverageDirection()).isNull();
        assertThat(vo.lastUpdated()).isNull();
        assertThat(vo.newSkillPointsInVersion()).isZero();
    }

    @Test
    @DisplayName("AC-52 产业标签总数为 0：覆盖率不可计算返回 null")
    void ac52_zeroDenominatorYieldsNullCoverage() {
        when(overviewMapper.countIndustryTags()).thenReturn(0L);
        when(overviewMapper.countCoveredIndustryTags(1L)).thenReturn(0L);

        CourseOverviewVO vo = service.overview(1L);

        assertThat(vo.knowledgeGraphCoveragePercent()).isNull();
        assertThat(vo.industryTagTotal()).isZero();
    }

    @Test
    @DisplayName("AC-52 课程体系不存在：显式 404")
    void ac52_missingSystemIsNotFound() {
        when(courseSystemMapper.findById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.overview(99L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    private static CatalogCount catalog(String name, long count) {
        CatalogCount row = new CatalogCount();
        row.setCatalog(name);
        row.setCount(count);
        return row;
    }
}
