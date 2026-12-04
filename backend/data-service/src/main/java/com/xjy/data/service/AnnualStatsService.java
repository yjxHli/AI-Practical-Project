package com.xjy.data.service;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.model.AnnualStatsVO.PracticeCard;
import com.xjy.data.model.AnnualStatsVO.RatioCard;
import com.xjy.data.model.CategoryAggregate;
import com.xjy.data.model.KeyConclusion;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 年度统计卡与关键结论：建议执行率、课程更新完成率、实践项目成果、关键结论。
 * 口径：建议来自 adjustment_suggestion；课程/实践项目来自 achievement_ledger（item_kind=ACHIEVEMENT），
 * 分母为 0 时比率显式为 null（不伪造）。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-stats`。
 */
@Service
public class AnnualStatsService {

    private static final String CATEGORY_COURSE = "COURSE_CONTENT";
    private static final String CATEGORY_PRACTICE = "PRACTICE_PROJECT";

    private final SuggestionMapper suggestionMapper;
    private final AchievementLedgerMapper achievementLedgerMapper;

    public AnnualStatsService(SuggestionMapper suggestionMapper,
                              AchievementLedgerMapper achievementLedgerMapper) {
        this.suggestionMapper = suggestionMapper;
        this.achievementLedgerMapper = achievementLedgerMapper;
    }

    public AnnualStatsVO annualStats(Integer year) {
        int targetYear = year == null ? LocalDate.now().getYear() : year;
        if (targetYear < 2000 || targetYear > 2100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "统计年度不合法: " + targetYear);
        }

        long total = suggestionMapper.countAll();
        long confirmed = suggestionMapper.countByStatus("CONFIRMED");
        RatioCard suggestionExecution = new RatioCard(percent(confirmed, total), confirmed, total);

        Map<String, CategoryAggregate> byCategory = achievementLedgerMapper.aggregate(targetYear)
                .stream()
                .collect(Collectors.toMap(CategoryAggregate::category, Function.identity(),
                        (first, second) -> first));

        CategoryAggregate course = byCategory.get(CATEGORY_COURSE);
        long courseYearly = course == null ? 0 : nullSafe(course.yearlyCompleted());
        long courseCumulative = course == null ? 0 : nullSafe(course.cumulative());
        RatioCard courseCompletion = new RatioCard(
                percent(courseYearly, courseCumulative), courseYearly, courseCumulative);

        CategoryAggregate practice = byCategory.get(CATEGORY_PRACTICE);
        PracticeCard practiceCard = practice == null
                ? new PracticeCard(null, null, null)
                : new PracticeCard(practice.yearlyCompleted(), practice.cumulative(),
                        scale1(practice.avgProgress()));

        List<KeyConclusion> conclusions = achievementLedgerMapper.listConclusions(targetYear);
        return new AnnualStatsVO(targetYear, suggestionExecution, courseCompletion, practiceCard,
                conclusions == null ? List.of() : conclusions);
    }

    /** 百分比（1 位小数）；分母 0 时返回 null。 */
    private static BigDecimal percent(long numerator, long denominator) {
        if (denominator <= 0) {
            return null;
        }
        return BigDecimal.valueOf(numerator).multiply(BigDecimal.valueOf(100))
                .divide(BigDecimal.valueOf(denominator), 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale1(BigDecimal value) {
        return value == null ? null : value.setScale(1, RoundingMode.HALF_UP);
    }

    private static long nullSafe(Integer value) {
        return value == null ? 0 : value;
    }
}
