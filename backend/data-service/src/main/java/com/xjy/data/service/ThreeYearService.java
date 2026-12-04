package com.xjy.data.service;

import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.CategoryAggregate;
import com.xjy.data.model.ThreeYearVO;
import com.xjy.data.model.ThreeYearVO.Totals;
import com.xjy.data.model.ThreeYearVO.YearPoint;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 近三年建设成效：以 achievement_ledger（item_kind=ACHIEVEMENT）为统一口径，
 * 当前年-2 ~ 当前年，输出每年更新课程数、新增实践项目数、技能点覆盖率与累计汇总。
 * Implements: spec.md#REQ-60、AC-62；plan.md#3.2 `/api/v1/reports/three-year`。
 */
@Service
public class ThreeYearService {

    private static final String CATEGORY_COURSE = "COURSE_CONTENT";
    private static final String CATEGORY_PRACTICE = "PRACTICE_PROJECT";
    private static final String CATEGORY_SKILL = "SKILL_POINT";

    private final AchievementLedgerMapper achievementLedgerMapper;

    public ThreeYearService(AchievementLedgerMapper achievementLedgerMapper) {
        this.achievementLedgerMapper = achievementLedgerMapper;
    }

    public ThreeYearVO threeYear() {
        int endYear = LocalDate.now().getYear();
        int startYear = endYear - 2;
        Map<Integer, List<CategoryAggregate>> byYear = achievementLedgerMapper
                .aggregateRange(startYear, endYear).stream()
                .collect(Collectors.groupingBy(CategoryAggregate::year));

        List<YearPoint> points = new ArrayList<>();
        int totalCourses = 0;
        int totalPractices = 0;
        List<BigDecimal> coverages = new ArrayList<>();
        for (int year = startYear; year <= endYear; year++) {
            Map<String, CategoryAggregate> categories = byYear.getOrDefault(year, List.of()).stream()
                    .collect(Collectors.toMap(CategoryAggregate::category, row -> row,
                            (first, second) -> first));
            CategoryAggregate course = categories.get(CATEGORY_COURSE);
            CategoryAggregate practice = categories.get(CATEGORY_PRACTICE);
            CategoryAggregate skill = categories.get(CATEGORY_SKILL);
            BigDecimal coverage = skill == null ? null : scale1(skill.avgProgress());
            if (course != null && course.yearlyCompleted() != null) {
                totalCourses += course.yearlyCompleted();
            }
            if (practice != null && practice.yearlyCompleted() != null) {
                totalPractices += practice.yearlyCompleted();
            }
            if (coverage != null) {
                coverages.add(coverage);
            }
            points.add(new YearPoint(year,
                    course == null ? null : course.yearlyCompleted(),
                    practice == null ? null : practice.yearlyCompleted(), coverage));
        }
        BigDecimal totalCoverage = coverages.isEmpty() ? null
                : coverages.stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                        .divide(BigDecimal.valueOf(coverages.size()), 1, RoundingMode.HALF_UP);
        return new ThreeYearVO(startYear, endYear, points,
                new Totals(totalCourses, totalPractices, totalCoverage));
    }

    private static BigDecimal scale1(BigDecimal value) {
        return value == null ? null : value.setScale(1, RoundingMode.HALF_UP);
    }
}
