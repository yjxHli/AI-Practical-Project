package com.xjy.data.service;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.SkillRankingMapper;
import com.xjy.data.model.AiInsightVO;
import com.xjy.data.model.ImportAnalysisAiResult;
import com.xjy.data.model.JobDemandCardVO;
import com.xjy.data.model.OverviewAiRequest;
import com.xjy.data.model.SkillTagStat;
import com.xjy.data.model.TagFirstSeen;
import com.xjy.data.model.TagFrequencyCount;
import com.xjy.data.stats.DashboardFilter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 看板/分析页 AI 洞察测试（REQ-32/REQ-42）。
 * 数量指标以库内统计为准；模型正常返回时合并热度指数；模型不可用时显式 UNAVAILABLE 并回退同比排序。
 */
@DisplayName("AiInsightService 看板 AI 洞察")
class AiInsightServiceTest {

    private final SkillRankingMapper skillRankingMapper = mock(SkillRankingMapper.class);
    private final SkillHeatCalculator skillHeatCalculator = mock(SkillHeatCalculator.class);
    private final DashboardService dashboardService = mock(DashboardService.class);
    private final AiClient aiClient = mock(AiClient.class);
    private AiInsightService service;

    private static final DashboardFilter FILTER =
            new DashboardFilter(DashboardFilter.PeriodType.QUARTER, "2026Q3", null, null, null);

    @BeforeEach
    void setUp() {
        service = new AiInsightService(skillRankingMapper, skillHeatCalculator,
                dashboardService, aiClient);
        when(skillRankingMapper.listTagStats(any())).thenReturn(List.of(
                new SkillTagStat(1L, "大模型应用开发", 120L, 20000.0),
                new SkillTagStat(2L, "RAG 工程", 80L, 18000.0)));
        when(skillRankingMapper.listTagFrequency(any())).thenReturn(List.of(
                new TagFrequencyCount(1L, 100L)));
        when(skillRankingMapper.listFirstSeenDates(any())).thenReturn(List.of(
                new TagFirstSeen(1L, LocalDate.of(2026, 8, 1)),
                new TagFirstSeen(2L, LocalDate.of(2025, 1, 1))));
        when(skillRankingMapper.averageSalary(any())).thenReturn(15000.0);
        when(skillHeatCalculator.compute(anyLong(), anyLong(), any(), anyLong(), any()))
                .thenReturn(new SkillHeatCalculator.Heat(92.4, 18.6, false),
                        new SkillHeatCalculator.Heat(79.8, 28.4, false));
        when(dashboardService.jobDemand(FILTER)).thenReturn(new JobDemandCardVO(
                1200L, null, null, List.of(), "去重职位数"));
    }

    @Test
    @DisplayName("REQ-42 模型正常返回：摘要/置信度来自模型，新增技能与热度指数来自库内统计")
    void insight_mergesAiResultWithLocalStats() {
        when(aiClient.analyzeOverview(any(OverviewAiRequest.class)))
                .thenReturn(new ImportAnalysisAiResult("技能需求向 AI 工程集中",
                        List.of("RAG 工程"), List.of(), 94.6, 3.1,
                        List.of(new ImportAnalysisAiResult.SkillHeatChange("RAG 工程", 25.1)),
                        null, null, null, null));

        AiInsightVO insight = service.insight(FILTER);

        assertThat(insight.status()).isEqualTo("OK");
        assertThat(insight.summary()).contains("AI 工程");
        assertThat(insight.skillTagTotal()).isEqualTo(2);
        assertThat(insight.newSkillCount()).isEqualTo(1);
        assertThat(insight.confidencePct()).isEqualTo(94.6);
        assertThat(insight.emergingSkills()).hasSize(1);
        assertThat(insight.emergingSkills().get(0).skillName()).isEqualTo("RAG 工程");
        assertThat(insight.emergingSkills().get(0).warningLevel()).isEqualTo("高预警");
        assertThat(insight.emergingSkills().get(0).heatIndex()).isEqualTo(79.8);
        assertThat(insight.skillChanges().get(0).growthPct()).isEqualTo(25.1);
    }

    @Test
    @DisplayName("REQ-42 模型不可用：显式 UNAVAILABLE，回退同比最高技能且置信度为 null")
    void insight_aiUnavailable_usesFallback() {
        when(aiClient.analyzeOverview(any(OverviewAiRequest.class)))
                .thenThrow(new RuntimeException("模型不可用"));

        AiInsightVO insight = service.insight(FILTER);

        assertThat(insight.status()).isEqualTo("UNAVAILABLE");
        assertThat(insight.message()).contains("AI 洞察暂不可用");
        assertThat(insight.confidencePct()).isNull();
        assertThat(insight.emergingSkills()).isNotEmpty();
        assertThat(insight.emergingSkills().get(0).skillName()).isEqualTo("RAG 工程");
        assertThat(insight.skillChanges()).isNotEmpty();
    }
}
