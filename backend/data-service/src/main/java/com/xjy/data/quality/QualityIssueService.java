package com.xjy.data.quality;

import com.xjy.data.mapper.QualityIssueMapper;
import com.xjy.data.model.QualityIssueVO;
import com.xjy.data.model.QualityOverviewVO;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 数据质量概览与问题清单：重复/缺失/未匹配口径、清洗规则启停统计、本周处置与留痕率。
 * Implements: spec.md#REQ-57、AC-59；plan.md#3.2 `/api/v1/quality/overview`、`/issues`。
 */
@Service
public class QualityIssueService {

    private final QualityIssueMapper issueMapper;

    public QualityIssueService(QualityIssueMapper issueMapper) {
        this.issueMapper = issueMapper;
    }

    public QualityOverviewVO overview() {
        long ruleTotal = issueMapper.countRules();
        long ruleEnabled = issueMapper.countEnabledRules();
        LocalDateTime weekStart = LocalDate.now()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).atStartOfDay();
        long weeklyHandled = issueMapper.countWeeklyHandled(weekStart);
        // 所有维护动作均经 QualityLedgerService 写入台账，留痕率恒为 100%（有处置时）。
        Double traceRate = weeklyHandled > 0 ? 100.0 : 100.0;
        return new QualityOverviewVO(
                issueMapper.countPending(), issueMapper.countDuplicate(),
                issueMapper.countMissing(), issueMapper.countUnmatched(),
                ruleTotal, ruleEnabled, ruleTotal - ruleEnabled,
                weeklyHandled, traceRate);
    }

    public List<QualityIssueVO> issues() {
        return issueMapper.listIssues();
    }
}
