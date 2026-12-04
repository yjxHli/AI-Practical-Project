package com.xjy.data.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 技能热度指数计算器：需求频次 + 薪资溢价 + 需求增速 三项加权，分值归一化到 0-100。
 * 权重可由 Nacos 配置（skill.heat.frequencyWeight/salaryWeight/growthWeight）覆盖，默认 0.4/0.3/0.3。
 * 标签列表与看板/分析页技能热度共用本计算器，保证同口径（ASM-10、C-09）。
 * Implements: spec.md#REQ-07、ASM-10、REQ-32、REQ-42、C-09。
 */
@Component
public class SkillHeatCalculator {

    private final double frequencyWeight;
    private final double salaryWeight;
    private final double growthWeight;

    public SkillHeatCalculator(
            @Value("${skill.heat.frequencyWeight:0.4}") double frequencyWeight,
            @Value("${skill.heat.salaryWeight:0.3}") double salaryWeight,
            @Value("${skill.heat.growthWeight:0.3}") double growthWeight) {
        this.frequencyWeight = frequencyWeight;
        this.salaryWeight = salaryWeight;
        this.growthWeight = growthWeight;
    }

    /**
     * 计算热度指数与同比。
     * 频次按近 12 个月标签最大频次归一；薪资溢价=标签均薪÷全岗位均薪，映射到 0-1；
     * 增速取同比正增长并映射到 0-1；加权后乘以 100 并截断到 [0,100]。
     */
    public Heat compute(long currentFreq, long previousFreq, Double tagAvgSalary,
                        long maxFreq, Double overallAvgSalary) {
        double yoy = previousFreq == 0
                ? (currentFreq > 0 ? 100.0 : 0.0)
                : round1((currentFreq - previousFreq) * 100.0 / previousFreq);

        double frequencyNorm = maxFreq <= 0 ? 0.0 : Math.min(1.0, (double) currentFreq / maxFreq);
        double salaryNorm = 0.0;
        if (tagAvgSalary != null && overallAvgSalary != null && overallAvgSalary > 0) {
            salaryNorm = clamp(tagAvgSalary / overallAvgSalary / 2.0, 0.0, 1.0);
        }
        double growthNorm = clamp(yoy / 100.0, 0.0, 1.0);

        double score = 100.0 * (frequencyWeight * frequencyNorm
                + salaryWeight * salaryNorm + growthWeight * growthNorm);
        boolean newTag = previousFreq == 0 && currentFreq > 0;
        return new Heat(round1(clamp(score, 0.0, 100.0)), yoy, newTag);
    }

    private static double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private static double round1(double value) {
        return Math.round(value * 10.0) / 10.0;
    }

    /** newTag=true 表示上期频次为 0 且本期有数据（前端显示“新晋”而非 +100%）。 */
    public record Heat(double heatIndex, double yoy, boolean newTag) {
    }
}
