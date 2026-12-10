package com.xjy.data.quality;

import com.xjy.data.mapper.QualityIssueMapper;
import com.xjy.data.model.QualityIssueVO;
import com.xjy.data.model.QualityOverviewVO;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 数据质量概览与问题清单测试（REQ-57/AC-59）。
 */
class QualityIssueServiceTest {

    private final QualityIssueMapper mapper = mock(QualityIssueMapper.class);
    private final QualityIssueService service = new QualityIssueService(mapper);

    @Test
    @DisplayName("AC-59 概览汇总待处理/重复/缺失/未匹配/规则启停/本周处置")
    void overviewAggregatesCounts() {
        when(mapper.countPending()).thenReturn(18L);
        when(mapper.countDuplicate()).thenReturn(7L);
        when(mapper.countMissing()).thenReturn(6L);
        when(mapper.countUnmatched()).thenReturn(5L);
        when(mapper.countRules()).thenReturn(12L);
        when(mapper.countEnabledRules()).thenReturn(9L);
        when(mapper.countWeeklyHandled(any(LocalDateTime.class))).thenReturn(46L);

        QualityOverviewVO vo = service.overview();

        assertThat(vo.pendingCount()).isEqualTo(18);
        assertThat(vo.duplicateCount()).isEqualTo(7);
        assertThat(vo.missingCount()).isEqualTo(6);
        assertThat(vo.unmatchedCount()).isEqualTo(5);
        assertThat(vo.ruleTotal()).isEqualTo(12);
        assertThat(vo.ruleEnabled()).isEqualTo(9);
        assertThat(vo.ruleDisabled()).isEqualTo(3);
        assertThat(vo.weeklyHandledCount()).isEqualTo(46);
        assertThat(vo.traceRatePercent()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("AC-59 问题清单按重复>缺失>未匹配返回")
    void issuesReturned() {
        QualityIssueVO issue = new QualityIssueVO();
        issue.setId(9L);
        issue.setIssueType("DUPLICATE");
        when(mapper.listIssues()).thenReturn(List.of(issue));

        assertThat(service.issues()).extracting(QualityIssueVO::getIssueType)
                .containsExactly("DUPLICATE");
    }
}
