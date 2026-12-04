package com.xjy.ai.service;

import com.xjy.ai.mq.TaggingModelClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AI 技能抽取测试（T117）。
 * Implements: spec.md#REQ-09、AC-11、AC-12；plan.md#5.2 ①；INV-03。
 */
class SkillExtractServiceTest {

    private static final long MODEL_ID = 1L;
    private static final String JOB_NAME = "Java 开发工程师";
    private static final String JD = "负责后端服务开发，熟悉 Java/Spring，使用 Git 与 AI 辅助编码。";

    private final TaggingModelClient modelClient = mock(TaggingModelClient.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<TaggingModelClient> modelClientProvider =
            mock(ObjectProvider.class);

    private SkillExtractService service;

    @BeforeEach
    void setUp() {
        when(modelClientProvider.getIfAvailable()).thenReturn(modelClient);
        service = new SkillExtractService(modelClientProvider);
    }

    @Test
    @DisplayName("AC-11 岗位文本抽取技能/工具/工程能力三类标签并保留（含原文依据与 AI 信号）")
    void ac11_extractThreeCategories_preservesTags() {
        when(modelClient.extractSkillTags(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.SkillExtraction(
                                List.of(tag("Java", "熟悉 Java", 0), tag("Spring", "熟悉 Spring", 0)),
                                List.of(tag("Git", "使用 Git", 0)),
                                List.of(tag("代码评审", "参与代码评审", 0)), "90%"), 88L));

        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> result =
                service.extract(MODEL_ID, JOB_NAME, JD);

        assertThat(result.tokenUsage()).isEqualTo(88L);
        assertThat(result.value().skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java", "Spring");
        assertThat(result.value().skills().get(0).evidence()).isEqualTo("熟悉 Java");
        assertThat(result.value().tools()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Git");
        assertThat(result.value().engineeringAbilities())
                .extracting(TaggingModelClient.SkillTag::name).containsExactly("代码评审");
        assertThat(result.value().confidence()).isEqualTo("90%");
    }

    @Test
    @DisplayName("AC-11 抽取标签去空白与去重并保持原有顺序")
    void ac11_extractTags_trimsAndDeduplicates() {
        when(modelClient.extractSkillTags(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.SkillExtraction(
                                List.of(tag(" Java ", "熟悉 Java", 0), tag(" ", "", 0),
                                        tag("Java", "再次提及 Java", 0), tag("Spring", "", 0)),
                                List.of(tag(" ", "", 0), tag("Git", "使用 Git", 0)),
                                List.of(), "80%"), 10L));

        TaggingModelClient.SkillExtraction extraction = service.extract(MODEL_ID, JOB_NAME, JD).value();

        assertThat(extraction.skills()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Java", "Spring");
        assertThat(extraction.skills().get(0).evidence()).isEqualTo("熟悉 Java");
        assertThat(extraction.tools()).extracting(TaggingModelClient.SkillTag::name)
                .containsExactly("Git");
        assertThat(extraction.engineeringAbilities()).isEmpty();
    }

    @Test
    @DisplayName("AC-11 某类无标签时返回空列表，不伪造标签")
    void ac11_emptyCategory_returnsEmptyList() {
        when(modelClient.extractSkillTags(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.SkillExtraction(
                                List.of(), List.of(), List.of(), "70%"), 5L));

        TaggingModelClient.SkillExtraction extraction = service.extract(MODEL_ID, JOB_NAME, JD).value();

        assertThat(extraction.skills()).isEmpty();
        assertThat(extraction.tools()).isEmpty();
        assertThat(extraction.engineeringAbilities()).isEmpty();
    }

    @Test
    @DisplayName("AC-12 模型输出缺少分类时显式失败，不产出不完整结果")
    void ac12_missingCategory_explicitFailure() {
        when(modelClient.extractSkillTags(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(
                        new TaggingModelClient.SkillExtraction(
                                List.of(tag("Java", "熟悉 Java", 0)), null,
                                List.of(tag("代码评审", "参与代码评审", 0)), "90%"), 10L));

        assertThatThrownBy(() -> service.extract(MODEL_ID, JOB_NAME, JD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("缺少工具分类");
    }

    @Test
    @DisplayName("AC-12 模型返回空结果时显式失败，不产出不完整结果")
    void ac12_nullResult_explicitFailure() {
        when(modelClient.extractSkillTags(MODEL_ID, JOB_NAME, JD)).thenReturn(
                new TaggingModelClient.CallResult<>(null, 10L));

        assertThatThrownBy(() -> service.extract(MODEL_ID, JOB_NAME, JD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("技能抽取结果为空");
    }

    @Test
    @DisplayName("REQ-09 岗位名称为空时显式失败，不发起抽取")
    void req09_blankJobName_explicitFailure() {
        assertThatThrownBy(() -> service.extract(MODEL_ID, " ", JD))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("岗位名称");
    }

    private static TaggingModelClient.SkillTag tag(String name, String evidence, int aiSignal) {
        return new TaggingModelClient.SkillTag(name, evidence, aiSignal);
    }
}
