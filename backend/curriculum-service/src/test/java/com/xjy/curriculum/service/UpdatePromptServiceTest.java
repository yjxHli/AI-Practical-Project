package com.xjy.curriculum.service;

import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.mapper.UpdateHintMapper;
import com.xjy.curriculum.model.IndustryTagHeat;
import com.xjy.curriculum.model.UpdateHintEntity;
import com.xjy.curriculum.model.UpdatePromptVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T198：技能变化对课程更新提示测试（AC-54/ASM-16）。
 * 六状态符号规则、待更新/高优先级标记、全量重建 update_hint、源不可用显式失败。
 * Implements: spec.md#REQ-54、AC-54、ASM-16；plan.md#3.2 `/course-updates/prompts`。
 */
@DisplayName("UpdatePromptService 课程更新提示（AC-54/ASM-16）")
class UpdatePromptServiceTest {

    private final IndustryTagClient industryTagClient = mock(IndustryTagClient.class);
    private final TagSyncMapper tagSyncMapper = mock(TagSyncMapper.class);
    private final UpdateHintMapper updateHintMapper = mock(UpdateHintMapper.class);
    private UpdatePromptService service;

    @BeforeEach
    void setUp() {
        service = new UpdatePromptService(industryTagClient, tagSyncMapper, updateHintMapper);
    }

    @Test
    @DisplayName("AC-54 六状态符号规则：未覆盖/已覆盖 × 增长正/零/负/不可计算")
    void ac54_sixStatusByCoverageAndGrowthSign() {
        when(industryTagClient.fetchHeat()).thenReturn(List.of(
                heat("Java", 100.0),
                heat("Spring", 0.0),
                heat("SQL", -50.0),
                heat("Rust", null)));
        when(tagSyncMapper.listIndustryCoverage()).thenReturn(List.of(
                new TagSyncMapper.TagCoverage("Java", 2L),
                new TagSyncMapper.TagCoverage("SQL", 1L)));

        List<UpdatePromptVO> prompts = service.prompts();

        assertThat(statusOf(prompts, "Java")).isEqualTo("课程补强");
        assertThat(statusOf(prompts, "Spring")).isEqualTo("建议增补");
        assertThat(statusOf(prompts, "SQL")).isEqualTo("覆盖充分");
        assertThat(statusOf(prompts, "Rust")).isEqualTo("维持现状");
    }

    @Test
    @DisplayName("ASM-16 待更新与高优先级标记：增长且未覆盖/已覆盖为高优先级")
    void asm16_marksPendingAndHighPriority() {
        when(industryTagClient.fetchHeat()).thenReturn(List.of(
                heat("Java", 100.0),
                heat("Spring", 0.0),
                heat("SQL", -50.0),
                heat("Rust", null)));
        when(tagSyncMapper.listIndustryCoverage()).thenReturn(List.of(
                new TagSyncMapper.TagCoverage("Java", 2L),
                new TagSyncMapper.TagCoverage("SQL", 1L)));

        List<UpdatePromptVO> prompts = service.prompts();

        assertThat(flagOf(prompts, "Java")).containsExactly(true, true);
        assertThat(flagOf(prompts, "Spring")).containsExactly(true, false);
        assertThat(flagOf(prompts, "SQL")).containsExactly(false, false);
        assertThat(flagOf(prompts, "Rust")).containsExactly(false, false);
    }

    @Test
    @DisplayName("AC-54 全量重建 update_hint：每条提示写入一条且含具体更新建议")
    void ac54_persistsHintsWithSuggestion() {
        when(industryTagClient.fetchHeat()).thenReturn(List.of(
                heat("Java", 100.0), heat("Spring", 0.0)));
        when(tagSyncMapper.listIndustryCoverage()).thenReturn(List.of(
                new TagSyncMapper.TagCoverage("Java", 2L)));

        service.prompts();

        verify(updateHintMapper).deleteAll();
        ArgumentCaptor<UpdateHintEntity> rows = ArgumentCaptor.forClass(UpdateHintEntity.class);
        verify(updateHintMapper, times(2)).insert(rows.capture());
        assertThat(rows.getAllValues()).allSatisfy(row ->
                assertThat(row.getSuggestionText()).isNotBlank());
        assertThat(rows.getAllValues()).extracting(UpdateHintEntity::getSkillName)
                .containsExactlyInAnyOrder("Java", "Spring");
        UpdateHintEntity java = rows.getAllValues().stream()
                .filter(row -> "Java".equals(row.getSkillName())).findFirst().orElseThrow();
        assertThat(java.getCourseCoverage()).isEqualTo("课程补强");
        assertThat(java.isPendingUpdate()).isTrue();
        assertThat(java.isHighPriority()).isTrue();
        assertThat(java.getGrowthRate()).isEqualTo(100.0);
    }

    @Test
    @DisplayName("AC-54 排序：高优先级在前，其次增长率降序，null 置后")
    void ac54_ordersHighPriorityThenGrowthDescNullsLast() {
        when(industryTagClient.fetchHeat()).thenReturn(List.of(
                heat("Rust", null), heat("SQL", -50.0), heat("Spring", 0.0), heat("Java", 100.0)));
        when(tagSyncMapper.listIndustryCoverage()).thenReturn(List.of(
                new TagSyncMapper.TagCoverage("Java", 2L),
                new TagSyncMapper.TagCoverage("SQL", 1L)));

        List<UpdatePromptVO> prompts = service.prompts();

        assertThat(prompts).extracting(UpdatePromptVO::skillName)
                .containsExactly("Java", "Spring", "SQL", "Rust");
    }

    @Test
    @DisplayName("AC-54 增长率超出 DECIMAL(5,2) 上限：按存储边界截断，响应与落库一致")
    void ac54_growthRateClampedToStorageLimit() {
        when(industryTagClient.fetchHeat()).thenReturn(List.of(heat("Go", 2500.0)));
        when(tagSyncMapper.listIndustryCoverage()).thenReturn(List.of());

        List<UpdatePromptVO> prompts = service.prompts();

        assertThat(prompts.get(0).growthRate()).isEqualTo(999.99);
        ArgumentCaptor<UpdateHintEntity> row = ArgumentCaptor.forClass(UpdateHintEntity.class);
        verify(updateHintMapper).insert(row.capture());
        assertThat(row.getValue().getGrowthRate()).isEqualTo(999.99);
    }

    @Test
    @DisplayName("AC-54 热度源不可用：显式失败且不重建 update_hint")
    void ac54_heatSourceUnavailableFailsExplicitly() {
        when(industryTagClient.fetchHeat()).thenReturn(null);

        assertThatThrownBy(() -> service.prompts())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("技能热度同步源不可用");
        verify(updateHintMapper, never()).deleteAll();
        verify(updateHintMapper, never()).insert(any());
    }

    @Test
    @DisplayName("AC-43 只读快照：读取已持久化 update_hint，不触发重建")
    void ac43_storedPromptsReadOnly() {
        when(updateHintMapper.selectAll()).thenReturn(List.of(
                stored("Java", "课程补强", "课程已覆盖但岗位需求上升，建议补强课程内容")));

        List<UpdatePromptVO> prompts = service.storedPrompts();

        assertThat(prompts).hasSize(1);
        assertThat(prompts.get(0).skillName()).isEqualTo("Java");
        assertThat(prompts.get(0).courseCoverage()).isEqualTo("课程补强");
        assertThat(prompts.get(0).pendingUpdate()).isTrue();
        verify(updateHintMapper, never()).deleteAll();
        verify(updateHintMapper, never()).insert(any());
    }

    private static UpdateHintEntity stored(String name, String coverage, String suggestion) {
        UpdateHintEntity entity = new UpdateHintEntity();
        entity.setStdTagRef(name);
        entity.setSkillName(name);
        entity.setGrowthRate(10.0);
        entity.setCourseCoverage(coverage);
        entity.setSuggestionText(suggestion);
        entity.setPendingUpdate(true);
        entity.setHighPriority(true);
        return entity;
    }

    private static IndustryTagHeat heat(String name, Double growth) {
        return new IndustryTagHeat(name, name, "技能", 10L, 5L, growth);
    }

    private static String statusOf(List<UpdatePromptVO> prompts, String name) {
        return prompts.stream().filter(p -> name.equals(p.skillName()))
                .findFirst().orElseThrow().courseCoverage();
    }

    private static List<Boolean> flagOf(List<UpdatePromptVO> prompts, String name) {
        UpdatePromptVO prompt = prompts.stream().filter(p -> name.equals(p.skillName()))
                .findFirst().orElseThrow();
        return List.of(prompt.pendingUpdate(), prompt.highPriority());
    }
}
