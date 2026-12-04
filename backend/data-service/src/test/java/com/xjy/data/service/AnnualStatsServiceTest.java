package com.xjy.data.service;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.model.CategoryAggregate;
import com.xjy.data.model.KeyConclusion;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T246：年度统计卡与关键结论测试（AC-61）。
 * 建议执行率、课程更新完成率、实践项目成果含资源完备度、关键结论支撑指标与跳转。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-stats`。
 */
@DisplayName("AnnualStatsService 年度统计卡与关键结论（AC-61）")
class AnnualStatsServiceTest {

    private SuggestionMapper suggestionMapper;
    private AchievementLedgerMapper ledgerMapper;
    private AnnualStatsService service;

    @BeforeEach
    void setUp() {
        suggestionMapper = mock(SuggestionMapper.class);
        ledgerMapper = mock(AchievementLedgerMapper.class);
        service = new AnnualStatsService(suggestionMapper, ledgerMapper);
    }

    @ParameterizedTest(name = "建议执行率 {0}/{1} → {2}%")
    @CsvSource({
            "3, 4, 75.0",
            "1, 3, 33.3",
            "5, 5, 100.0"
    })
    @DisplayName("AC-61 建议执行率=已确认建议数/建议总数（1 位小数）")
    void ac61_suggestionExecutionRate(long confirmed, long total, BigDecimal expected) {
        when(suggestionMapper.countAll()).thenReturn(total);
        when(suggestionMapper.countByStatus("CONFIRMED")).thenReturn(confirmed);
        when(ledgerMapper.aggregate(2026)).thenReturn(List.of());
        when(ledgerMapper.listConclusions(2026)).thenReturn(List.of());

        AnnualStatsVO vo = service.annualStats(2026);

        assertThat(vo.suggestionExecution().percent()).isEqualByComparingTo(expected);
        assertThat(vo.suggestionExecution().numerator()).isEqualTo(confirmed);
        assertThat(vo.suggestionExecution().denominator()).isEqualTo(total);
    }

    @Test
    @DisplayName("AC-61 统计卡与关键结论：课程更新完成率、实践项目成果（含资源完备度）、结论支撑指标与跳转")
    void ac61_fullAnnualStats() {
        when(suggestionMapper.countAll()).thenReturn(4L);
        when(suggestionMapper.countByStatus("CONFIRMED")).thenReturn(3L);
        when(ledgerMapper.aggregate(2026)).thenReturn(List.of(
                new CategoryAggregate(2026, "COURSE_CONTENT", 6, 10, null),
                new CategoryAggregate(2026, "PRACTICE_PROJECT", 2, 5, new BigDecimal("80.00"))));
        when(ledgerMapper.listConclusions(2026)).thenReturn(List.of(
                new KeyConclusion("课程内容与产业需求匹配度持续提升", "课程更新完成率 60.0%",
                        "/analysis/job-structure")));

        AnnualStatsVO vo = service.annualStats(2026);

        assertThat(vo.year()).isEqualTo(2026);
        assertThat(vo.suggestionExecution().percent()).isEqualByComparingTo("75.0");
        assertThat(vo.courseUpdateCompletion().percent()).isEqualByComparingTo("60.0");
        assertThat(vo.courseUpdateCompletion().numerator()).isEqualTo(6);
        assertThat(vo.courseUpdateCompletion().denominator()).isEqualTo(10);
        assertThat(vo.practiceProject().yearlyCompleted()).isEqualTo(2);
        assertThat(vo.practiceProject().cumulative()).isEqualTo(5);
        assertThat(vo.practiceProject().resourceCompletenessPercent()).isEqualByComparingTo("80.0");
        assertThat(vo.conclusions()).hasSize(1);
        assertThat(vo.conclusions().get(0).conclusion()).isEqualTo("课程内容与产业需求匹配度持续提升");
        assertThat(vo.conclusions().get(0).supportMetric()).isEqualTo("课程更新完成率 60.0%");
        assertThat(vo.conclusions().get(0).jumpRef()).isEqualTo("/analysis/job-structure");
    }

    @Test
    @DisplayName("AC-61 分母为 0 或无台账数据：执行率/完成率为 null，实践项目无数据不伪造")
    void ac61_zeroDenominatorAndMissingLedger() {
        when(suggestionMapper.countAll()).thenReturn(0L);
        when(suggestionMapper.countByStatus("CONFIRMED")).thenReturn(0L);
        when(ledgerMapper.aggregate(2026)).thenReturn(List.of());
        when(ledgerMapper.listConclusions(2026)).thenReturn(List.of());

        AnnualStatsVO vo = service.annualStats(2026);

        assertThat(vo.suggestionExecution().percent()).isNull();
        assertThat(vo.suggestionExecution().numerator()).isZero();
        assertThat(vo.courseUpdateCompletion().percent()).isNull();
        assertThat(vo.courseUpdateCompletion().numerator()).isZero();
        assertThat(vo.courseUpdateCompletion().denominator()).isZero();
        assertThat(vo.practiceProject().yearlyCompleted()).isNull();
        assertThat(vo.practiceProject().cumulative()).isNull();
        assertThat(vo.practiceProject().resourceCompletenessPercent()).isNull();
        assertThat(vo.conclusions()).isEmpty();
    }

    @Test
    @DisplayName("AC-61 统计年度缺省为当前年、非法年度显式 400 且不查询数据")
    void ac61_yearValidation() {
        when(ledgerMapper.aggregate(2026)).thenReturn(List.of());
        when(ledgerMapper.listConclusions(2026)).thenReturn(List.of());

        AnnualStatsVO vo = service.annualStats(null);

        assertThat(vo.year()).isEqualTo(java.time.LocalDate.now().getYear());

        assertThatThrownBy(() -> service.annualStats(1999))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(ledgerMapper, org.mockito.Mockito.never()).aggregate(1999);
    }
}
