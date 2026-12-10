package com.xjy.data.service;

import com.xjy.context.UserContext;
import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.AchievementRow;
import com.xjy.data.model.AnnualConclusionAiRequest;
import com.xjy.data.model.AnnualConclusionAiResult;
import com.xjy.data.model.AnnualStatsVO;
import com.xjy.data.model.AnnualStatsVO.PracticeCard;
import com.xjy.data.model.AnnualStatsVO.RatioCard;
import com.xjy.data.model.JobDetailVO;
import com.xjy.data.model.KeyConclusion;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.SkillRankingVO;
import com.xjy.data.stats.JobDetailService;
import com.xjy.data.stats.SkillRankingService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T370：年度关键结论生成与落库测试（AC-61）。
 * 汇总年度统计/成果台账/岗位与技能 Top5，调用 AI 生成并替换该年度结论；
 * 权限/模型失败显式报错且不删除旧结论。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/api/v1/reports/annual-conclusions/generate`。
 */
@DisplayName("AnnualConclusionService 年度关键结论（AC-61）")
class AnnualConclusionServiceTest {

    private static final UserContext.CurrentUser ANALYST = new UserContext.CurrentUser(
            3001L, List.of("数据分析员"), List.of("报告编制"), "全校");

    private final AiClient aiClient = mock(AiClient.class);
    private final AnnualStatsService annualStatsService = mock(AnnualStatsService.class);
    private final AchievementLedgerMapper achievementLedgerMapper = mock(AchievementLedgerMapper.class);
    private final JobDetailService jobDetailService = mock(JobDetailService.class);
    private final SkillRankingService skillRankingService = mock(SkillRankingService.class);
    private final AnnualConclusionStoreService storeService = mock(AnnualConclusionStoreService.class);
    private AnnualConclusionService service;

    @BeforeEach
    void setUp() {
        service = new AnnualConclusionService(aiClient, annualStatsService,
                achievementLedgerMapper, jobDetailService, skillRankingService, storeService);
        when(annualStatsService.annualStats(2026)).thenReturn(new AnnualStatsVO(2026,
                new RatioCard(new BigDecimal("75.0"), 3, 4),
                new RatioCard(new BigDecimal("60.0"), 6, 10),
                new PracticeCard(2, 5, new BigDecimal("80.0")), List.of()));
        when(jobDetailService.jobDetails(any(), eq(1), eq(5))).thenReturn(new PageVO<>(
                List.of(new JobDetailVO("Java开发", "软件研发", 8, null,
                        List.of("Java"), 90.0, "紧缺")), 1));
        when(skillRankingService.ranking(any(), eq(5))).thenReturn(new SkillRankingVO(
                List.of(new SkillRankingVO.RankingItem(1, 1L, "Java", 8, 10.0, 90.0, false)),
                5, 1));
        when(achievementLedgerMapper.listAchievements(2026)).thenReturn(List.of(
                new AchievementRow("COURSE_CONTENT", "课程体系升级", 1, 3,
                        "计算机学院", new BigDecimal("100.0"), "已完成")));
    }

    @Test
    @DisplayName("AC-61 生成成功：汇总年度数据、规范化跳转并替换该年度结论")
    void ac61_generateSuccess() {
        when(aiClient.generateAnnualConclusions(any())).thenReturn(List.of(
                new AnnualConclusionAiResult("建议执行率稳步提升",
                        "建议执行率 75.0%（3/4）", "/suggestions"),
                new AnnualConclusionAiResult("技能结构向 AI 倾斜",
                        "Java 热度 90.0", "/not-allowed")));

        List<KeyConclusion> conclusions = service.generate(2026, ANALYST);

        ArgumentCaptor<AnnualConclusionAiRequest> request =
                ArgumentCaptor.forClass(AnnualConclusionAiRequest.class);
        verify(aiClient).generateAnnualConclusions(request.capture());
        assertThat(request.getValue().year()).isEqualTo(2026);
        assertThat(request.getValue().dataSummary())
                .contains("年度=2026", "建议执行率=75%（3/4）", "岗位需求Top5", "Java开发(8)",
                        "技能热度Top5", "成果台账", "课程体系升级");

        assertThat(conclusions).hasSize(2);
        assertThat(conclusions.get(0).jumpRef()).isEqualTo("/suggestions");
        assertThat(conclusions.get(1).jumpRef()).isEqualTo("/analysis");
        verify(storeService).replace(2026, conclusions);
    }

    @Test
    @DisplayName("AC-61 无报告编制权限：显式 403，不调用模型")
    void ac61_requiresReportCompilePermission() {
        UserContext.CurrentUser teacher = new UserContext.CurrentUser(
                3002L, List.of("教师"), List.of("资源下载"), "全校");

        assertThatThrownBy(() -> service.generate(2026, teacher))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verifyNoInteractions(aiClient);
    }

    @Test
    @DisplayName("AC-61 模型不可用：显式 503，保留旧结论不落库")
    void ac61_modelFailureKeepsOldConclusions() {
        when(aiClient.generateAnnualConclusions(any()))
                .thenThrow(new RuntimeException("模型服务不可用"));

        assertThatThrownBy(() -> service.generate(2026, ANALYST))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
        verify(storeService, never()).replace(anyInt(), anyList());
    }

    @Test
    @DisplayName("AC-61 模型返回空结论：显式 503，不删除旧结论")
    void ac61_emptyResultExplicitFailure() {
        when(aiClient.generateAnnualConclusions(any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.generate(2026, ANALYST))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
        verify(storeService, never()).replace(anyInt(), anyList());
    }

    @Test
    @DisplayName("AC-61 模型输出含空结论/空指标：过滤无效项并最多保留 5 条")
    void ac61_invalidItemsFilteredAndCappedAtFive() {
        when(aiClient.generateAnnualConclusions(any())).thenReturn(List.of(
                new AnnualConclusionAiResult("结论一", "指标 10%", "/analysis"),
                new AnnualConclusionAiResult(null, "指标缺失结论", "/analysis"),
                new AnnualConclusionAiResult("结论二", "指标 20%", "/suggestions"),
                new AnnualConclusionAiResult("结论三", " ", "/analysis"),
                new AnnualConclusionAiResult("结论四", "指标 40%", "/courses"),
                new AnnualConclusionAiResult("结论五", "指标 50%", "/reports"),
                new AnnualConclusionAiResult("结论六", "指标 60%", "/analysis"),
                new AnnualConclusionAiResult("结论七", "指标 70%", "/analysis")));

        List<KeyConclusion> conclusions = service.generate(2026, ANALYST);

        assertThat(conclusions).hasSize(5);
        assertThat(conclusions).extracting(KeyConclusion::conclusion)
                .containsExactly("结论一", "结论二", "结论四", "结论五", "结论六");
        verify(storeService).replace(2026, conclusions);
    }

    @Test
    @DisplayName("AC-61 模型输出全部无效：显式 503，保留旧结论")
    void ac61_allInvalidResultsExplicitFailure() {
        when(aiClient.generateAnnualConclusions(any())).thenReturn(List.of(
                new AnnualConclusionAiResult(null, "指标 10%", "/analysis"),
                new AnnualConclusionAiResult("结论缺少指标", null, "/analysis")));

        assertThatThrownBy(() -> service.generate(2026, ANALYST))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode())
                                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        verify(storeService, never()).replace(anyInt(), anyList());
    }
}
