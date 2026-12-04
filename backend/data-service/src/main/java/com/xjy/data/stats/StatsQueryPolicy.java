package com.xjy.data.stats;

/**
 * 统计口径唯一出口：去重（INV-01）、有效职位（INV-02）、标注完成（INV-09）过滤条件不散落。
 * StatsMapper.xml 直接引用 {@link #where(Scope)}，保证 Java 判定与 SQL 口径同源（AD-09）。
 * Implements: spec.md#INV-01、INV-02、INV-06、INV-09、AC-20、AC-85；plan.md#2.4、#4.3。
 */
public final class StatsQueryPolicy {

    private static final String BASE_FILTER = "discard_flag = 0 AND duplicate_flag = 0";
    private static final String LABELED_JOB_FILTER =
        BASE_FILTER + " AND labeling_status = 'COMPLETED'";
    private static final String EFFECTIVE_JOB_FILTER =
        LABELED_JOB_FILTER + " AND job_family IS NOT NULL";
    private static final String AI_COLLAB_FILTER =
        EFFECTIVE_JOB_FILTER + " AND ai_collab_flag = 1";

    private StatsQueryPolicy() {
    }

    /** 统计口径范围：总量 / 已打标岗位（技能标签口径） / 有效职位（岗位族） / AI 协同。 */
    public enum Scope {
        TOTAL,
        LABELED_JOB,
        EFFECTIVE_JOB,
        AI_COLLAB
    }

    /** 单条岗位记录的口径判定（与 SQL 过滤条件一一对应）。 */
    public record StatsRow(
        boolean discardFlag,
        boolean duplicateFlag,
        String jobFamily,
        String labelingStatus,
        boolean aiCollabFlag) {
    }

    /** 统计 SQL 的 WHERE 片段，供 StatsMapper.xml 统一引用。 */
    public static String where(Scope scope) {
        if (scope == null) {
            throw new IllegalArgumentException("统计口径范围不能为空");
        }
        return switch (scope) {
            case TOTAL -> BASE_FILTER;
            case LABELED_JOB -> LABELED_JOB_FILTER;
            case EFFECTIVE_JOB -> EFFECTIVE_JOB_FILTER;
            case AI_COLLAB -> AI_COLLAB_FILTER;
        };
    }

    /** 判断记录是否计入指定口径（用于服务层判定与口径回归测试）。 */
    public static boolean included(StatsRow row, Scope scope) {
        if (row.discardFlag() || row.duplicateFlag()) {
            return false;
        }
        if (scope == Scope.TOTAL) {
            return true;
        }
        if (scope == Scope.LABELED_JOB) {
            return "COMPLETED".equals(row.labelingStatus());
        }
        if (!"COMPLETED".equals(row.labelingStatus()) || row.jobFamily() == null) {
            return false;
        }
        return scope == Scope.EFFECTIVE_JOB || row.aiCollabFlag();
    }
}
