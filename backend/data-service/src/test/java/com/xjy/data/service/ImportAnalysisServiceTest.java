package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.client.AiClient;
import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.ImportResultMapper;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.CourseSkillPointSnapshotVO;
import com.xjy.data.model.ImportAnalysisAiRequest;
import com.xjy.data.model.ImportAnalysisAiResult;
import com.xjy.data.model.ImportAnalysisPreviewVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T322：导入自动分析预览测试（AC-80 展示扩展，保留 spec 自动流程）。
 * 已完成任务四阶段全部完成；分析中/失败按任务状态推导阶段；指标口径=本批次有效记录。
 * Implements: spec.md#REQ-06、AC-80、AC-56；plan.md#3.2 `/imports/tasks/{id}/analysis`（v3.43.0）。
 */
@DisplayName("ImportAnalysisService 导入分析预览（AC-80）")
class ImportAnalysisServiceTest {

    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private final ImportResultMapper importResultMapper = mock(ImportResultMapper.class);
    private final AiClient aiClient = mock(AiClient.class);
    private final CourseClient courseClient = mock(CourseClient.class);
    private final ImportTagAiMappingService importTagAiMappingService =
            mock(ImportTagAiMappingService.class);
    private ImportAnalysisService service;

    @BeforeEach
    void setUp() {
        when(courseClient.skillPoints()).thenReturn(List.of());
        when(importTaskMapper.claimAiAnalysis(anyLong())).thenReturn(1);
        when(importTagAiMappingService.apply(1L, "IMP-20261112-018"))
                .thenReturn(new ImportTagAiMappingService.MappingOutcome("SUCCESS",
                        "AI 自动映射 0 条未映射标签"));
        service = new ImportAnalysisService(importTaskMapper, importResultMapper, aiClient,
                courseClient, importTagAiMappingService, new ObjectMapper());
    }

    private static ImportTaskMapper.TaskSummary task(String status) {
        return new ImportTaskMapper.TaskSummary(1L, "IMP-20261112-018", "jobs.xlsx",
                "k", 1024L, 1000, status);
    }

    private void stubMetrics() {
        when(importResultMapper.countBatchRecords(1L)).thenReturn(328640L);
        when(importResultMapper.countValidRecords(1L)).thenReturn(321376L);
        when(importResultMapper.countEffectiveRecords(1L)).thenReturn(321376L);
        when(importResultMapper.countDistinctTags(1L)).thenReturn(326L);
        when(importResultMapper.countDistinctJobNames(1L)).thenReturn(86L);
        when(importResultMapper.listTopTags(1L, 6)).thenReturn(List.of(
                new ImportResultMapper.TagFrequency("大模型应用开发", 120L),
                new ImportResultMapper.TagFrequency("RAG 工程", 80L)));
    }

    @Test
    @DisplayName("AC-80 已完成任务：四阶段全部完成，指标与本批次有效记录一致")
    void ac80_completedTaskStagesAndMetrics() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        when(importTaskMapper.findModelVersion(1L)).thenReturn("v3.6");
        stubMetrics();

        ImportAnalysisPreviewVO preview = service.preview(1L);

        assertThat(preview.taskCode()).isEqualTo("IMP-20261112-018");
        assertThat(preview.status()).isEqualTo("COMPLETED");
        assertThat(preview.stages()).hasSize(4);
        assertThat(preview.stages()).extracting(ImportAnalysisPreviewVO.Stage::code)
                .containsExactly("NORMALIZE", "SKILL_EXTRACT", "HEAT", "PREDICT");
        assertThat(preview.stages()).allMatch(stage -> "DONE".equals(stage.status()));
        assertThat(preview.skillTagTotal()).isEqualTo(326);
        assertThat(preview.jobCategoryCount()).isEqualTo(86);
        assertThat(preview.dataQualityRate()).isEqualTo(97.8);
        assertThat(preview.modelVersion()).isEqualTo("v3.6");
        assertThat(preview.topSkills()).extracting(ImportAnalysisPreviewVO.SkillChange::skillName)
                .containsExactly("大模型应用开发", "RAG 工程");
        assertThat(preview.topSkills().get(0).recordCount()).isEqualTo(120);
    }

    @Test
    @DisplayName("REQ-06 点击开始分析后：返回大模型新兴技能/置信度/技能热度变化，数量指标以库内统计为准")
    void completedTask_includesAiAnalysis() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        when(importTaskMapper.findModelVersion(1L)).thenReturn("v3.6");
        stubMetrics();
        when(importResultMapper.countNewSkillTags(1L)).thenReturn(18L);
        when(importResultMapper.countNewJobFamilies(1L)).thenReturn(3L);
        when(aiClient.analyzeImport(any(ImportAnalysisAiRequest.class)))
                .thenReturn(new ImportAnalysisAiResult("技能需求向 AI 工程集中",
                        List.of("Agent", "RAG"),
                        List.of(new ImportAnalysisAiResult.MatchedSkillPoint("Java 后端开发",
                                "Java 程序设计", "岗位要求 Java、Spring Boot")),
                        94.6, 3.1,
                        List.of(new ImportAnalysisAiResult.SkillHeatChange("大模型应用开发", 18.6)),
                        "岗位收敛为 3 类岗位族",
                        "抽取 326 个技能标签，以 AI 工程能力为主",
                        "大模型应用开发热度上升 18.6%",
                        "下季度 AI 应用开发需求继续上升"));

        ImportAnalysisPreviewVO preview = service.analyze(1L);

        assertThat(preview.aiStatus()).isEqualTo("OK");
        assertThat(preview.aiAnalysis()).isNotNull();
        assertThat(preview.aiAnalysis().newSkillCount()).isEqualTo(18);
        assertThat(preview.aiAnalysis().newJobFamilyCount()).isEqualTo(3);
        assertThat(preview.aiAnalysis().emergingSkills()).containsExactly("Agent", "RAG");
        assertThat(preview.aiAnalysis().matchedSkillPoints()).extracting(
                        ImportAnalysisPreviewVO.MatchedSkillPoint::pointName)
                .containsExactly("Java 后端开发");
        assertThat(preview.aiAnalysis().confidencePct()).isEqualTo(94.6);
        assertThat(preview.aiAnalysis().skillChanges()).extracting(
                        ImportAnalysisPreviewVO.SkillHeatChange::skillName)
                .containsExactly("大模型应用开发");
        assertThat(preview.stages()).extracting(ImportAnalysisPreviewVO.Stage::detail)
                .containsExactly("岗位收敛为 3 类岗位族",
                        "抽取 326 个技能标签，以 AI 工程能力为主",
                        "大模型应用开发热度上升 18.6%",
                        "下季度 AI 应用开发需求继续上升");

        ArgumentCaptor<String> jsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(importTaskMapper).updateAiAnalysis(eq(1L), eq("OK"), isNull(), jsonCaptor.capture());
        when(importTaskMapper.findAiAnalysis(1L)).thenReturn(
                new ImportTaskMapper.AnalysisResultRow("OK", null, jsonCaptor.getValue()));

        ImportAnalysisPreviewVO reloaded = service.preview(1L);
        assertThat(reloaded.aiStatus()).isEqualTo("OK");
        assertThat(reloaded.aiAnalysis()).isNotNull();
        assertThat(reloaded.aiAnalysis().emergingSkills()).containsExactly("Agent", "RAG");
        assertThat(reloaded.aiAnalysis().confidencePct()).isEqualTo(94.6);
        verify(aiClient, times(1)).analyzeImport(any(ImportAnalysisAiRequest.class));
    }

    @Test
    @DisplayName("REQ-06 分析成功后回填实际模型版本，预览与阶段展示真实版本")
    void analyze_backfillsRealModelVersion() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        when(importTaskMapper.findModelVersion(1L)).thenReturn(null, "deepseek-chat");
        stubMetrics();
        when(aiClient.analyzeImport(any(ImportAnalysisAiRequest.class)))
                .thenReturn(new ImportAnalysisAiResult("摘要", List.of(), List.of(), 90.0, 1.0,
                        List.of(), "标准化结论", "抽取结论", "热度结论", "趋势结论",
                        "deepseek-chat"));

        ImportAnalysisPreviewVO preview = service.analyze(1L);

        verify(importTaskMapper).updateModelVersion(1L, "deepseek-chat");
        assertThat(preview.modelVersion()).isEqualTo("deepseek-chat");
    }

    @Test
    @DisplayName("REQ-56 点击开始分析：请求携带本批次真实记录样本，AI 据此产出四阶段结论")
    void completedTask_sendsTableSamplesToAi() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        stubMetrics();
        when(importResultMapper.listAnalysisSamples(1L, 50)).thenReturn(List.of(
                new ImportResultMapper.AnalysisSample("Java 开发工程师", "上海", "15-25K",
                        "SOFTWARE_RD", "Java、Spring Boot", "负责后端服务设计与开发")));
        when(aiClient.analyzeImport(any(ImportAnalysisAiRequest.class)))
                .thenReturn(new ImportAnalysisAiResult("摘要", List.of(), List.of(), 90.0, 1.0,
                        List.of(), "标准化结论", "抽取结论", "热度结论", "趋势结论"));

        service.analyze(1L);

        org.mockito.ArgumentCaptor<ImportAnalysisAiRequest> captor =
                org.mockito.ArgumentCaptor.forClass(ImportAnalysisAiRequest.class);
        org.mockito.Mockito.verify(aiClient).analyzeImport(captor.capture());
        assertThat(captor.getValue().samples()).containsExactly(
                new ImportAnalysisAiRequest.AnalysisSample("Java 开发工程师", "上海", "15-25K",
                        "SOFTWARE_RD", "Java、Spring Boot", "负责后端服务设计与开发"));
    }

    @Test
    @DisplayName("REQ-18 点击开始分析：请求携带课程已有技能点及关联标签，供模型判断岗位覆盖")
    void completedTask_sendsCourseSkillPointsToAi() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        stubMetrics();
        when(courseClient.skillPoints()).thenReturn(List.of(
                new CourseSkillPointSnapshotVO(11L, 1L, "软件工程", "后端开发",
                        "Java 后端开发", List.of("Java", "Spring Boot")),
                new CourseSkillPointSnapshotVO(12L, 1L, "软件工程", "数据工程",
                        "数据建模", List.of("SQL"))));
        when(aiClient.analyzeImport(any(ImportAnalysisAiRequest.class)))
                .thenReturn(new ImportAnalysisAiResult("摘要", List.of(), List.of(), 90.0, 1.0,
                        List.of(), "标准化结论", "抽取结论", "热度结论", "趋势结论"));

        service.analyze(1L);

        org.mockito.ArgumentCaptor<ImportAnalysisAiRequest> captor =
                org.mockito.ArgumentCaptor.forClass(ImportAnalysisAiRequest.class);
        org.mockito.Mockito.verify(aiClient).analyzeImport(captor.capture());
        assertThat(captor.getValue().courseSkillPoints()).containsExactly(
                new ImportAnalysisAiRequest.CourseSkillPoint("软件工程", "后端开发",
                        "Java 后端开发", List.of("Java", "Spring Boot")),
                new ImportAnalysisAiRequest.CourseSkillPoint("软件工程", "数据工程",
                        "数据建模", List.of("SQL")));
    }

    @Test
    @DisplayName("REQ-18 课程技能点不可用：显式 UNAVAILABLE，不调用模型伪造覆盖结论")
    void completedTask_courseSkillPointsUnavailable_marksExplicitStatus() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        stubMetrics();
        when(courseClient.skillPoints()).thenThrow(new RuntimeException("curriculum 不可用"));

        ImportAnalysisPreviewVO preview = service.analyze(1L);

        assertThat(preview.aiStatus()).isEqualTo("UNAVAILABLE");
        assertThat(preview.aiAnalysis()).isNull();
        assertThat(preview.aiMessage()).contains("课程技能点数据不可用");
        org.mockito.Mockito.verify(aiClient, org.mockito.Mockito.never())
                .analyzeImport(any(ImportAnalysisAiRequest.class));
    }

    @Test
    @DisplayName("REQ-06 大模型不可用：基础指标照常返回，aiStatus 显式标记 UNAVAILABLE")
    void completedTask_aiUnavailable_marksExplicitStatus() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        stubMetrics();
        when(aiClient.analyzeImport(any(ImportAnalysisAiRequest.class)))
                .thenThrow(new RuntimeException("模型不可用"));

        ImportAnalysisPreviewVO preview = service.analyze(1L);

        assertThat(preview.aiStatus()).isEqualTo("UNAVAILABLE");
        assertThat(preview.aiAnalysis()).isNull();
        assertThat(preview.aiMessage()).contains("AI 分析暂不可用");
        assertThat(preview.skillTagTotal()).isEqualTo(326);
    }

    @Test
    @DisplayName("REQ-06 仅预览不触发 AI：aiStatus=NOT_RUN，需点击开始分析才调用模型")
    void preview_doesNotTriggerAi() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        stubMetrics();

        ImportAnalysisPreviewVO preview = service.preview(1L);

        assertThat(preview.aiStatus()).isEqualTo("NOT_RUN");
        assertThat(preview.aiAnalysis()).isNull();
        org.mockito.Mockito.verify(aiClient, org.mockito.Mockito.never())
                .analyzeImport(any(ImportAnalysisAiRequest.class));
    }

    @Test
    @DisplayName("REQ-06 打标未完成时点击开始分析：显式 409，不调用模型")
    void analyze_whenNotCompleted_conflict() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("ANALYZING"));
        stubMetrics();

        assertThatThrownBy(() -> service.analyze(1L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        org.mockito.Mockito.verify(aiClient, org.mockito.Mockito.never())
                .analyzeImport(any(ImportAnalysisAiRequest.class));
    }

    @Test
    @DisplayName("AC-80 分析中任务：技能抽取进行中，热度与预测待开始")
    void ac80_analyzingTaskShowsRunningStage() {        when(importTaskMapper.findTaskById(1L)).thenReturn(task("ANALYZING"));
        stubMetrics();

        ImportAnalysisPreviewVO preview = service.preview(1L);

        assertThat(preview.stages()).extracting(ImportAnalysisPreviewVO.Stage::status)
                .containsExactly("DONE", "RUNNING", "PENDING", "PENDING");
    }

    @Test
    @DisplayName("AC-80 失败任务：技能抽取阶段显式失败，不伪造完成")
    void ac80_failedTaskShowsFailedStage() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("FAILED"));
        stubMetrics();

        ImportAnalysisPreviewVO preview = service.preview(1L);

        assertThat(preview.stages().get(1).status()).isEqualTo("FAILED");
        assertThat(preview.stages().get(2).status()).isEqualTo("PENDING");
        assertThat(preview.stages().get(3).status()).isEqualTo("PENDING");
    }

    @Test
    @DisplayName("AC-80 无有效记录时质量率为 0.0；模型版本缺失保持 null 不伪造")
    void ac80_zeroRecordsAndMissingModelVersion() {
        when(importTaskMapper.findTaskById(1L)).thenReturn(task("COMPLETED"));
        when(importTaskMapper.findModelVersion(1L)).thenReturn(null);
        when(importResultMapper.countBatchRecords(1L)).thenReturn(0L);
        when(importResultMapper.countValidRecords(1L)).thenReturn(0L);
        when(importResultMapper.countEffectiveRecords(1L)).thenReturn(0L);
        when(importResultMapper.countDistinctTags(1L)).thenReturn(0L);
        when(importResultMapper.countDistinctJobNames(1L)).thenReturn(0L);
        when(importResultMapper.listTopTags(1L, 6)).thenReturn(List.of());

        ImportAnalysisPreviewVO preview = service.preview(1L);

        assertThat(preview.dataQualityRate()).isEqualTo(0.0);
        assertThat(preview.modelVersion()).isNull();
        assertThat(preview.stages().get(2).detail()).contains("未记录");
        assertThat(preview.topSkills()).isEmpty();
    }

    @Test
    @DisplayName("AC-80 导入任务不存在：显式 404")
    void ac80_taskNotFound() {
        when(importTaskMapper.findTaskById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.preview(9L))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
