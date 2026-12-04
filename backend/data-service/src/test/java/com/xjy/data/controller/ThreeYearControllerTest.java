package com.xjy.data.controller;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.CategoryAggregate;
import com.xjy.data.model.ThreeYearVO;
import com.xjy.data.service.ThreeYearService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T248：近三年建设成效测试（AC-62）。
 * 分组柱状图（更新课程数/新增实践项目数/技能点覆盖率）与累计汇总与实际一致。
 * Implements: spec.md#REQ-60、AC-62；plan.md#3.2 `/api/v1/reports/three-year`。
 */
@DisplayName("ThreeYear 近三年建设成效（AC-62）")
class ThreeYearControllerTest {

    private AchievementLedgerMapper ledgerMapper;
    private ThreeYearService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ledgerMapper = mock(AchievementLedgerMapper.class);
        service = new ThreeYearService(ledgerMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(new ThreeYearController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-62 近三年均有建设数据：逐年课程/实践项目/技能点覆盖率与三年累计汇总一致")
    void ac62_threeYearWithData() {
        int end = LocalDate.now().getYear();
        int start = end - 2;
        when(ledgerMapper.aggregateRange(start, end)).thenReturn(List.of(
                new CategoryAggregate(start, "COURSE_CONTENT", 3, 12, null),
                new CategoryAggregate(start, "PRACTICE_PROJECT", 1, 5, null),
                new CategoryAggregate(start, "SKILL_POINT", null, null, new BigDecimal("60.00")),
                new CategoryAggregate(start + 1, "COURSE_CONTENT", 4, 16, null),
                new CategoryAggregate(start + 1, "PRACTICE_PROJECT", 2, 7, null),
                new CategoryAggregate(start + 1, "SKILL_POINT", null, null, new BigDecimal("70.00")),
                new CategoryAggregate(end, "COURSE_CONTENT", 5, 21, null),
                new CategoryAggregate(end, "PRACTICE_PROJECT", 1, 8, null),
                new CategoryAggregate(end, "SKILL_POINT", null, null, new BigDecimal("80.00"))));

        ThreeYearVO vo = service.threeYear();

        verify(ledgerMapper).aggregateRange(start, end);
        assertThat(vo.startYear()).isEqualTo(start);
        assertThat(vo.endYear()).isEqualTo(end);
        assertThat(vo.years()).extracting(ThreeYearVO.YearPoint::year)
                .containsExactly(start, start + 1, end);
        assertThat(vo.years().get(0).updatedCourseCount()).isEqualTo(3);
        assertThat(vo.years().get(0).newPracticeProjectCount()).isEqualTo(1);
        assertThat(vo.years().get(0).skillPointCoveragePercent()).isEqualByComparingTo("60.0");
        assertThat(vo.years().get(1).updatedCourseCount()).isEqualTo(4);
        assertThat(vo.years().get(2).updatedCourseCount()).isEqualTo(5);
        assertThat(vo.totals().updatedCourseCount()).isEqualTo(12);
        assertThat(vo.totals().newPracticeProjectCount()).isEqualTo(4);
        assertThat(vo.totals().skillPointCoveragePercent()).isEqualByComparingTo("70.0");
    }

    @Test
    @DisplayName("AC-62 部分年度无建设数据：该年度指标为 null，累计汇总仅统计有数据年度")
    void ac62_missingYearIsNull() {
        int end = LocalDate.now().getYear();
        int start = end - 2;
        when(ledgerMapper.aggregateRange(start, end)).thenReturn(List.of(
                new CategoryAggregate(end, "COURSE_CONTENT", 2, 9, null),
                new CategoryAggregate(end, "PRACTICE_PROJECT", 3, 6, null),
                new CategoryAggregate(end, "SKILL_POINT", null, null, new BigDecimal("88.00"))));

        ThreeYearVO vo = service.threeYear();

        assertThat(vo.years().get(0).updatedCourseCount()).isNull();
        assertThat(vo.years().get(0).newPracticeProjectCount()).isNull();
        assertThat(vo.years().get(0).skillPointCoveragePercent()).isNull();
        assertThat(vo.totals().updatedCourseCount()).isEqualTo(2);
        assertThat(vo.totals().newPracticeProjectCount()).isEqualTo(3);
        assertThat(vo.totals().skillPointCoveragePercent()).isEqualByComparingTo("88.0");
    }

    @Test
    @DisplayName("AC-62 GET /api/v1/reports/three-year 返回分组柱状图数据与累计汇总")
    void ac62_endpoint() throws Exception {
        int end = LocalDate.now().getYear();
        when(ledgerMapper.aggregateRange(end - 2, end)).thenReturn(List.of(
                new CategoryAggregate(end, "COURSE_CONTENT", 2, 9, null),
                new CategoryAggregate(end, "PRACTICE_PROJECT", 3, 6, null),
                new CategoryAggregate(end, "SKILL_POINT", null, null, new BigDecimal("88.00"))));

        mockMvc.perform(get("/api/v1/reports/three-year"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.years.length()").value(3))
                .andExpect(jsonPath("$.data.years[2].updatedCourseCount").value(2))
                .andExpect(jsonPath("$.data.years[2].newPracticeProjectCount").value(3))
                .andExpect(jsonPath("$.data.years[2].skillPointCoveragePercent").value(88.0))
                .andExpect(jsonPath("$.data.totals.updatedCourseCount").value(2))
                .andExpect(jsonPath("$.data.totals.skillPointCoveragePercent").value(88.0));
    }
}
