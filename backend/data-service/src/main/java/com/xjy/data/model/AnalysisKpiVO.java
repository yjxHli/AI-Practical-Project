package com.xjy.data.model;

/**
 * 分析页 4 KPI 响应：岗位需求总量、技能标签热度、AI 协同岗位结构、数据覆盖企业 + 有效样本数口径。
 * 各卡口径与看板一致（去重、时间归属=招聘需求发布时间）；缺失数据显式 null，不伪造。
 * Implements: spec.md#REQ-39、AC-41；plan.md#3.2 AnalysisKpiVO（v3.8）。
 */
public record AnalysisKpiVO(
    JobDemandCardVO jobDemand,
    SkillHeatKpi skillHeat,
    AiCollabVO aiCollab,
    EnterpriseCoverageVO enterpriseCoverage,
    JobCategoryKpi jobCategory,
    RecruitCycleKpi recruitCycle,
    CourseCoverageKpi courseCoverage,
    SupplyDemandKpi supplyDemand,
    long effectiveSampleCount,
    String sampleNote) {

    /** 重点岗位类别 KPI：筛选范围内岗位类别数 + 本期首次出现的新增类别数。 */
    public record JobCategoryKpi(long totalCategoryCount, long newCategoryCount,
                                 boolean labelingInProgress) {
    }

    /**
     * 平均招聘周期 KPI：发布日期 → 导入/采集时间的平均天数（近似值）。
     * 缺少可用时间或没有样本时为 null，前端显式“无法计算”。
     */
    public record RecruitCycleKpi(Double averageDays) {
    }

    /**
     * 课程技能覆盖率 KPI（替代原“人才供需比”）：技能标签命中课程标准标签的已打标岗位数
     * ÷ 已打标岗位数 × 100%。课程服务不可用或无已打标岗位时 coveragePercent 为 null，
     * note 显式说明原因。
     */
    public record CourseCoverageKpi(
        Double coveragePercent,
        long coveredJobCount,
        long labeledJobCount,
        String note,
        boolean labelingInProgress) {
    }

    /**
     * 人才供需比 KPI（演示口径）：岗位需求量 ÷ 周期内人才供给人数，ratio = 1 : N。
     * 供给取自演示表 talent_supply_demo；无供给数据时 computable=false、ratio 为 null，前端显式“无法计算”。
     */
    public record SupplyDemandKpi(boolean computable, Double ratio, long demandCount,
                                  long supplyCount, String note) {
    }

    /**
     * 技能标签热度 KPI：热度均值（0-100，C-09 口径全部标签平均）、上升/下降标签数、去重标签数。
     * 无标签数据时 avgHeatIndex 为 null（显式空值），升降计数为 0。
     */
    public record SkillHeatKpi(
        Double avgHeatIndex,
        long risingTagCount,
        long fallingTagCount,
        long distinctTagCount) {
    }
}
