package com.xjy.ai.service;

import com.xjy.ai.model.SuggestionInput;
import com.xjy.ai.model.SuggestionPromptVO;
import com.xjy.ai.model.SuggestionTaskMessage;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * AI 建议生成：基于岗位技能需求与课程技能快照做多因子加权（需求归一 0.6 + 未覆盖 0.4），
 * 按建议范围产出标准提示词结构（类型/优先级/标题/描述/依据），不修改课程数据（INV-05）。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 SuggestionPromptVO。
 */
@Service
public class SuggestionAnalysisService {

    static final String TYPE_DIRECTION = "专业方向";
    static final String TYPE_CONTENT = "课程内容";
    static final String TYPE_SKILL_POINT = "知识技能点";

    static final String LEVEL_HIGH = "高优先级";
    static final String LEVEL_MEDIUM = "中优先级";
    static final String LEVEL_LOW = "低优先级";

    static final double DEMAND_WEIGHT = 0.6;
    static final double GAP_WEIGHT = 0.4;

    private static final Map<String, String> FAMILY_LABELS = Map.of(
            "SOFTWARE_RD", "软件研发",
            "DATA_AI", "数据与 AI",
            "TEST_OPS", "测试运维");

    public List<SuggestionPromptVO> prompts(SuggestionTaskMessage task, SuggestionInput input) {
        if (task == null || input == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议分析输入不能为空");
        }
        Set<String> scopes = new HashSet<>();
        if (task.scopes() != null) {
            for (String scope : task.scopes()) {
                if (scope != null && !scope.isBlank()) {
                    scopes.add(scope.trim().toUpperCase(Locale.ROOT));
                }
            }
        }
        List<SuggestionPromptVO> prompts = new ArrayList<>();
        List<SuggestionInput.FamilyDemand> families = input.familyDemands() == null
                ? List.of() : input.familyDemands();
        if (scopes.contains("DIRECTION") && !families.isEmpty()) {
            prompts.add(directionPrompt(families));
        }
        List<SuggestionInput.HotSkill> hotSkills = input.hotSkills() == null
                ? List.of() : input.hotSkills();
        long maxDemand = hotSkills.stream()
                .mapToLong(SuggestionInput.HotSkill::demandCount).max().orElse(0);
        Set<Long> courseTagIds = input.courseTagIds() == null ? Set.of()
                : new HashSet<>(input.courseTagIds());
        if (scopes.contains("SKILL_POINT")) {
            prompts.addAll(skillPointPrompts(hotSkills, courseTagIds, maxDemand));
        }
        if (scopes.contains("COURSE_CONTENT")) {
            prompts.addAll(courseContentPrompts(hotSkills, courseTagIds, maxDemand));
        }
        return prompts;
    }

    /** 专业方向：岗位族需求 TOP1，需求占比 ≥50% 为高优先级。 */
    private static SuggestionPromptVO directionPrompt(List<SuggestionInput.FamilyDemand> families) {
        SuggestionInput.FamilyDemand top = families.get(0);
        long total = families.stream().mapToLong(SuggestionInput.FamilyDemand::demand).sum();
        double share = total == 0 ? 0 : (double) top.demand() / total;
        String label = familyLabel(top.jobFamily());
        String percent = percent(share);
        return new SuggestionPromptVO(TYPE_DIRECTION, share >= 0.5 ? LEVEL_HIGH : LEVEL_MEDIUM,
                "优化专业方向：" + label,
                "岗位需求集中于" + label + "（" + top.demand() + " 个有效职位，占比 " + percent
                        + "），建议优化专业方向与课程结构",
                List.of("岗位族需求分布：" + label + " " + top.demand() + " 个有效职位（占比 " + percent + "）"));
    }

    /** 知识技能点：岗位需求高且课程未覆盖（加权得分 ≥0.5 为高优先级）。 */
    private static List<SuggestionPromptVO> skillPointPrompts(List<SuggestionInput.HotSkill> hotSkills,
                                                              Set<Long> courseTagIds, long maxDemand) {
        List<SuggestionPromptVO> prompts = new ArrayList<>();
        for (SuggestionInput.HotSkill skill : hotSkills) {
            if (courseTagIds.contains(skill.stdTagId())) {
                continue;
            }
            double norm = maxDemand == 0 ? 0 : (double) skill.demandCount() / maxDemand;
            double score = DEMAND_WEIGHT * norm + GAP_WEIGHT;
            prompts.add(new SuggestionPromptVO(TYPE_SKILL_POINT,
                    score >= 0.5 ? LEVEL_HIGH : LEVEL_MEDIUM,
                    "新增技能点：" + skill.tagName(),
                    "岗位需求 " + skill.demandCount() + " 次且课程未覆盖，建议新增相关技能点",
                    List.of("岗位技能需求：" + skill.tagName() + "（" + skill.demandCount()
                                    + " 个有效职位）",
                            "课程技能快照未包含该标准技能标签")));
        }
        return prompts;
    }

    /** 课程内容：已覆盖且需求较高的技能，建议补强课程内容。 */
    private static List<SuggestionPromptVO> courseContentPrompts(
            List<SuggestionInput.HotSkill> hotSkills, Set<Long> courseTagIds, long maxDemand) {
        List<SuggestionPromptVO> prompts = new ArrayList<>();
        for (SuggestionInput.HotSkill skill : hotSkills) {
            if (!courseTagIds.contains(skill.stdTagId())) {
                continue;
            }
            double norm = maxDemand == 0 ? 0 : (double) skill.demandCount() / maxDemand;
            prompts.add(new SuggestionPromptVO(TYPE_CONTENT,
                    norm >= 0.5 ? LEVEL_MEDIUM : LEVEL_LOW,
                    "补强课程内容：" + skill.tagName(),
                    "课程已覆盖该技能且岗位需求 " + skill.demandCount() + " 次，建议更新课程内容与案例",
                    List.of("岗位技能需求：" + skill.tagName() + "（" + skill.demandCount()
                                    + " 个有效职位）",
                            "课程技能快照已包含该标准技能标签")));
        }
        return prompts;
    }

    private static String familyLabel(String jobFamily) {
        return FAMILY_LABELS.getOrDefault(jobFamily, jobFamily);
    }

    private static String percent(double ratio) {
        return BigDecimal.valueOf(ratio * 100).setScale(1, RoundingMode.HALF_UP) + "%";
    }
}
