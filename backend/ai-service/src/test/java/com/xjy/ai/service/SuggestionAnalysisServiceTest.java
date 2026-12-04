package com.xjy.ai.service;

import com.xjy.ai.model.SuggestionInput;
import com.xjy.ai.model.SuggestionPromptVO;
import com.xjy.ai.model.SuggestionTaskMessage;
import com.xjy.web.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T209：AI 建议多因子加权分析测试（AC-25）。
 * 按标准提示词输出类型/优先级/标题/描述/依据；范围过滤；未覆盖技能高优先级。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 SuggestionPromptVO。
 */
@DisplayName("SuggestionAnalysisService 多因子加权分析（AC-25）")
class SuggestionAnalysisServiceTest {

    private SuggestionAnalysisService service;

    private static final SuggestionTaskMessage TASK = new SuggestionTaskMessage("SUG-1",
            "2025-2026", "V1", "QUARTER", "2026Q3",
            List.of("DIRECTION", "COURSE_CONTENT", "SKILL_POINT"), null, 15);

    private static final SuggestionInput INPUT = new SuggestionInput(15,
            List.of(new SuggestionInput.HotSkill(1L, "Java", 10L),
                    new SuggestionInput.HotSkill(2L, "Spring", 5L)),
            List.of(2L),
            List.of(new SuggestionInput.FamilyDemand("SOFTWARE_RD", 15L)));

    @BeforeEach
    void setUp() {
        service = new SuggestionAnalysisService();
    }

    @Test
    @DisplayName("AC-25 标准输出：专业方向/知识技能点/课程内容三类，含类型、优先级、标题、描述与依据")
    void ac25_standardPrompts() {
        List<SuggestionPromptVO> prompts = service.prompts(TASK, INPUT);

        assertThat(prompts).hasSize(3);
        SuggestionPromptVO direction = prompts.get(0);
        assertThat(direction.recommendedType()).isEqualTo("专业方向");
        assertThat(direction.level()).isEqualTo("高优先级");
        assertThat(direction.title()).contains("软件研发");
        assertThat(direction.accordingTo()).isNotEmpty();

        SuggestionPromptVO skillPoint = prompts.get(1);
        assertThat(skillPoint.recommendedType()).isEqualTo("知识技能点");
        assertThat(skillPoint.level()).isEqualTo("高优先级");
        assertThat(skillPoint.title()).contains("Java");
        assertThat(skillPoint.desc()).contains("未覆盖");
        assertThat(skillPoint.accordingTo()).hasSize(2);

        SuggestionPromptVO content = prompts.get(2);
        assertThat(content.recommendedType()).isEqualTo("课程内容");
        assertThat(content.level()).isEqualTo("中优先级");
        assertThat(content.title()).contains("Spring");
        assertThat(content.accordingTo()).hasSize(2);
    }

    @Test
    @DisplayName("AC-25 建议范围过滤：仅知识技能点时只输出未覆盖技能")
    void ac25_scopeFilter() {
        SuggestionTaskMessage onlySkillPoint = new SuggestionTaskMessage("SUG-2", "2025-2026",
                "V1", "QUARTER", "2026Q3", List.of("SKILL_POINT"), null, 15);

        List<SuggestionPromptVO> prompts = service.prompts(onlySkillPoint, INPUT);

        assertThat(prompts).hasSize(1);
        assertThat(prompts.get(0).recommendedType()).isEqualTo("知识技能点");
        assertThat(prompts.get(0).title()).contains("Java");
    }

    @Test
    @DisplayName("AC-25 全部技能均已覆盖：知识技能点范围无建议（不伪造）")
    void ac25_allCoveredYieldsNoSkillPrompt() {
        SuggestionTaskMessage onlySkillPoint = new SuggestionTaskMessage("SUG-3", "2025-2026",
                "V1", "QUARTER", "2026Q3", List.of("SKILL_POINT"), null, 15);
        SuggestionInput covered = new SuggestionInput(15,
                List.of(new SuggestionInput.HotSkill(1L, "Java", 10L)), List.of(1L), List.of());

        assertThat(service.prompts(onlySkillPoint, covered)).isEmpty();
    }

    @Test
    @DisplayName("AC-25 输入为空：显式 400")
    void ac25_nullInputRejected() {
        assertThatThrownBy(() -> service.prompts(TASK, null))
                .isInstanceOf(ApiException.class);
    }
}
