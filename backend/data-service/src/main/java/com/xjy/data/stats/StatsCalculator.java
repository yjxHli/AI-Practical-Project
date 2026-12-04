package com.xjy.data.stats;

/**
 * 同比/环比纯函数计算器：统计口径单点，供看板与分析接口复用（AD-09）。
 * 同期/上期为 0 或无数据时显式返回“无法计算”，不以 0% 冒充（AC-17/UH-06）。
 * Implements: spec.md#INV-06、AC-15、AC-16、AC-17；plan.md#2.4、#5.2 ②。
 */
public final class StatsCalculator {

    private StatsCalculator() {
    }

    /** 同比 =(本期−上年同期)/上年同期×100%。 */
    public static ChangeRate yoy(long current, Long samePeriodLastYear) {
        return rate(current, samePeriodLastYear);
    }

    /** 环比 =(本期−上一期)/上一期×100%（季度对季度、年度对年度由调用方传入对应基数）。 */
    public static ChangeRate periodOverPeriod(long current, Long previousPeriod) {
        return rate(current, previousPeriod);
    }

    private static ChangeRate rate(long current, Long base) {
        if (base == null || base == 0L) {
            return ChangeRate.notComputable();
        }
        return ChangeRate.computable((current - base) * 100.0 / base);
    }

    /**
     * 变化率结果。computable=false 时 percent 必须为 null，避免消费方误显示 0%。
     */
    public record ChangeRate(boolean computable, Double percent) {

        public static ChangeRate computable(double percent) {
            return new ChangeRate(true, percent);
        }

        public static ChangeRate notComputable() {
            return new ChangeRate(false, null);
        }
    }
}
