package com.xjy.data.service;

import com.alibaba.excel.EasyExcel;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.AnalysisExportCmd;
import com.xjy.data.model.EngineInfoVO;
import com.xjy.data.model.JobStructureVO;
import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.stats.JobStructureService;
import com.xjy.data.stats.SkillTrendService;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T231：分析导出与分析引擎信息测试（AC-46）。
 * 分析集/岗位明细/技能清单可导出为 xlsx，字段与页面口径一致；引擎信息展示模型版本/样本数/状态。
 * Implements: spec.md#REQ-45、REQ-46、AC-46；plan.md#3.2 `/api/v1/analysis/exports`、`/engine-info`（v3.39.0）。
 */
@DisplayName("AnalysisExportService 分析导出与引擎信息（AC-46）")
class AnalysisExportServiceTest {

    private final JobStructureService jobStructureService = mock(JobStructureService.class);
    private final SkillTrendService skillTrendService = mock(SkillTrendService.class);
    private final ImportTaskMapper importTaskMapper = mock(ImportTaskMapper.class);
    private AnalysisExportService service;

    @BeforeEach
    void setUp() {
        service = new AnalysisExportService(jobStructureService, skillTrendService, importTaskMapper);
        when(jobStructureService.jobStructure(any(), isNull(), isNull(), isNull()))
                .thenReturn(jobStructure());
        when(skillTrendService.skillTrend(any())).thenReturn(skillTrend());
    }

    @Test
    @DisplayName("AC-46 导出岗位明细：xlsx 可下载且字段与分析视图一致")
    void ac46_jobDetailsExportContainsJobRows() {
        AnalysisExportService.ExportFile file =
                service.export(new AnalysisExportCmd("JOB_DETAILS", "YEAR", "2026", null, null, null));

        assertThat(file.fileName()).isEqualTo("analysis-JOB_DETAILS-2026.xlsx");
        assertThat(file.content()).isNotEmpty();
        List<Map<Integer, String>> headers = read(file.content(), 0, 0);
        assertThat(headers.get(0).get(0)).isEqualTo("岗位名称");
        assertThat(headers.get(0).get(6)).isEqualTo("状态");
        List<Map<Integer, String>> rows = read(file.content(), 0, 1);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get(0)).isEqualTo("Java开发");
        assertThat(rows.get(0).get(1)).isEqualTo("10");
        assertThat(rows.get(0).get(4)).isEqualTo("Java,Spring");
        assertThat(rows.get(0).get(6)).isEqualTo("关注");
    }

    @Test
    @DisplayName("AC-46 导出技能清单：xlsx 可下载且字段与分析视图一致")
    void ac46_skillListExportContainsSkillRows() {
        AnalysisExportService.ExportFile file =
                service.export(new AnalysisExportCmd("SKILL_LIST", "YEAR", "2026", null, null, null));

        assertThat(file.fileName()).isEqualTo("analysis-SKILL_LIST-2026.xlsx");
        List<Map<Integer, String>> headers = read(file.content(), 0, 0);
        assertThat(headers.get(0).get(0)).isEqualTo("技能名称");
        assertThat(headers.get(0).get(6)).isEqualTo("更新提示");
        List<Map<Integer, String>> rows = read(file.content(), 0, 1);
        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).get(0)).isEqualTo("Java");
        assertThat(rows.get(0).get(5)).isEqualTo("基本匹配");
        assertThat(rows.get(0).get(6)).isEqualTo("维持现状");
    }

    @Test
    @DisplayName("AC-46 导出分析集：岗位明细与技能清单两个工作表")
    void ac46_analysisSetExportContainsBothSheets() {
        AnalysisExportService.ExportFile file =
                service.export(new AnalysisExportCmd("ANALYSIS_SET", "YEAR", "2026", null, null, null));

        assertThat(read(file.content(), 0, 1).get(0).get(0)).isEqualTo("Java开发");
        assertThat(read(file.content(), 1, 1).get(0).get(0)).isEqualTo("Java");
    }

    @Test
    @DisplayName("AC-46 引擎信息：模型版本、本次分析样本数与运行状态")
    void ac46_engineInfoShowsVersionSamplesAndStatus() {
        when(importTaskMapper.findLatestAnalysis())
                .thenReturn(new ImportTaskMapper.LatestAnalysis(1200L, "qwen-v1", "HIGH"));
        when(importTaskMapper.countLatestAnalysisSamples()).thenReturn(42L);
        when(importTaskMapper.countAnalyzingTasks()).thenReturn(0L);

        EngineInfoVO info = service.engineInfo();

        assertThat(info.modelVersion()).isEqualTo("qwen-v1");
        assertThat(info.sampleCount()).isEqualTo(42L);
        assertThat(info.status()).isEqualTo("就绪");
    }

    @Test
    @DisplayName("AC-46 引擎信息：分析运行中显式状态")
    void ac46_engineInfoShowsRunning() {
        when(importTaskMapper.findLatestAnalysis())
                .thenReturn(new ImportTaskMapper.LatestAnalysis(1200L, "qwen-v1", "HIGH"));
        when(importTaskMapper.countLatestAnalysisSamples()).thenReturn(42L);
        when(importTaskMapper.countAnalyzingTasks()).thenReturn(2L);

        assertThat(service.engineInfo().status()).isEqualTo("运行中");
    }

    @Test
    @DisplayName("AC-46 无分析记录：版本/样本数不伪造")
    void ac46_engineInfoWithoutAnalysisIsExplicit() {
        when(importTaskMapper.findLatestAnalysis()).thenReturn(null);
        when(importTaskMapper.countAnalyzingTasks()).thenReturn(0L);

        EngineInfoVO info = service.engineInfo();

        assertThat(info.modelVersion()).isNull();
        assertThat(info.sampleCount()).isNull();
        assertThat(info.status()).isEqualTo("就绪");
        verify(importTaskMapper, never()).countLatestAnalysisSamples();
    }

    @Test
    @DisplayName("AC-46 导出类型非法显式 400")
    void ac46_invalidExportTypeRejected() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.export(
                        new AnalysisExportCmd("OTHER", "YEAR", "2026", null, null, null)))
                .isInstanceOf(com.xjy.web.ApiException.class);
    }

    private static List<Map<Integer, String>> read(byte[] content, int sheetNo, int headRowNumber) {
        return EasyExcel.read(new ByteArrayInputStream(content))
                .sheet(sheetNo).headRowNumber(headRowNumber).doReadSync();
    }

    private static JobStructureVO jobStructure() {
        return new JobStructureVO(
                new JobStructureVO.SalaryCombo(List.of(
                        new JobStructureVO.QuarterPoint("2026Q1", 10L, 15000.0))),
                new JobStructureVO.CityDistribution(List.of(), null, null, null, null, null),
                List.of(new JobStructureVO.JobStructureItem("Java开发", 10L,
                        ChangeRate.computable(20.0), 15000.0, List.of("Java", "Spring"),
                        List.of(new JobStructureVO.CoreSkill(1L, "Java")),
                        55.5, "关注")),
                "去重有效职位数");
    }

    private static SkillTrendVO skillTrend() {
        return new SkillTrendVO(List.of(), new SkillTrendVO.Summary(80.0, 1L, 0L, 1L),
                List.of(new SkillTrendVO.SkillDetail(1L, "Java", 82.5, 5.0, false, 8L,
                        List.of("Java开发"), "基本匹配", "维持现状")),
                "去重有效职位数");
    }
}
