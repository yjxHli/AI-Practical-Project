package com.xjy.data.stats;

import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 看板/分析统一筛选：周期（季度/年度/近四个季度）、区域（长三角全域/省/市）、行业、岗位族。
 * 企业为数据字段与查询条件，不属于筛选维度（C-04）。参数非法时显式拒绝（PARAM_INVALID）。
 * Implements: spec.md#REQ-12、REQ-39、AC-14、AC-34、AC-41；plan.md#3.2 DashboardFilter。
 */
public record DashboardFilter(
    PeriodType periodType,
    String periodValue,
    String region,
    String industry,
    String jobFamily) {

    public enum PeriodType {
        QUARTER,
        YEAR,
        /** 近四个季度：periodValue 为结束季度，查询区间向前连续 4 个季度（spec.md#REQ-39）。 */
        RECENT_4_QUARTERS
    }

    private static final Pattern QUARTER_PATTERN = Pattern.compile("[0-9]{4}Q[1-4]");
    private static final Pattern YEAR_PATTERN = Pattern.compile("[0-9]{4}");
    private static final Set<String> JOB_FAMILIES =
        Set.of("SOFTWARE_RD", "DATA_AI", "TEST_OPS", "PRODUCT_DESIGN");
    private static final String YANGTZE_DELTA = "长三角";
    private static final String YANGTZE_DELTA_ALL = "长三角全域";
    private static final String ALL_INDUSTRIES = "全部行业";

    public DashboardFilter {
        if (periodType == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "分析周期类型不能为空（QUARTER|YEAR）");
        }
        periodValue = normalize(periodValue);
        if (periodValue == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "分析周期取值不能为空");
        }
        boolean valid = switch (periodType) {
            case QUARTER, RECENT_4_QUARTERS -> QUARTER_PATTERN.matcher(periodValue).matches();
            case YEAR -> YEAR_PATTERN.matcher(periodValue).matches();
        };
        if (!valid) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "分析周期取值与类型不匹配: " + periodValue);
        }
        region = normalize(region);
        industry = normalize(industry);
        jobFamily = normalize(jobFamily);
        if (ALL_INDUSTRIES.equals(industry)) {
            industry = null;
        }
        if (jobFamily != null && !JOB_FAMILIES.contains(jobFamily)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "岗位族仅支持 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN: " + jobFamily);
        }
    }

    /** 未指定区域（或显式“长三角/长三角全域”）视为长三角全域。 */
    public boolean allYangtzeDelta() {
        return region == null || YANGTZE_DELTA.equals(region) || YANGTZE_DELTA_ALL.equals(region);
    }

    /** 解析周期类型参数；空值返回 null，非法值显式拒绝（PARAM_INVALID）。 */
    public static PeriodType parsePeriodType(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return PeriodType.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                "分析周期类型仅支持 QUARTER|YEAR|RECENT_4_QUARTERS: " + value);
        }
    }

    /** 周期起始日（含），按招聘需求发布时间归属；近四个季度回溯 3 个季度。 */
    public LocalDate periodStart() {
        int year = Integer.parseInt(periodValue.substring(0, 4));
        if (periodType == PeriodType.YEAR) {
            return LocalDate.of(year, 1, 1);
        }
        int quarter = periodValue.charAt(5) - '0';
        LocalDate quarterStart = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
        return periodType == PeriodType.RECENT_4_QUARTERS
            ? quarterStart.minusMonths(9) : quarterStart;
    }

    /** 是否为近四个季度滚动窗口（以 end 季度为终点向前 4 个连续季度）。 */
    public boolean rollingFourQuarters() {
        return periodType == PeriodType.RECENT_4_QUARTERS;
    }

    /** 周期结束日（含）；近四个季度以结束季度末为准（不随起点回溯）。 */
    public LocalDate periodEnd() {
        if (periodType == PeriodType.YEAR) {
            return LocalDate.of(Integer.parseInt(periodValue), 12, 31);
        }
        int year = Integer.parseInt(periodValue.substring(0, 4));
        int quarter = periodValue.charAt(5) - '0';
        LocalDate quarterStart = LocalDate.of(year, (quarter - 1) * 3 + 1, 1);
        return quarterStart.plusMonths(3).minusDays(1);
    }

    private static String normalize(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
