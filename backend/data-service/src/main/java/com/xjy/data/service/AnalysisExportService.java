package com.xjy.data.service;

import com.alibaba.excel.EasyExcel;
import com.alibaba.excel.ExcelWriter;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.model.AnalysisExportCmd;
import com.xjy.data.model.EngineInfoVO;
import com.xjy.data.model.JobStructureVO;
import com.xjy.data.model.SkillTrendVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.JobStructureService;
import com.xjy.data.stats.SkillTrendService;
import com.xjy.data.stats.StatsCalculator.ChangeRate;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 分析导出与分析引擎信息：导出复用岗位需求结构/技能热度趋势结果（与页面同口径），
 * 空值显式"无数据"；引擎信息取最近一次自动分析的模型版本与去重有效样本数。
 * Implements: spec.md#REQ-45、REQ-46、AC-46；plan.md#3.2 `/api/v1/analysis/exports`、`/engine-info`（v3.39.0）。
 */
@Service
public class AnalysisExportService {

    static final String TYPE_ANALYSIS_SET = "ANALYSIS_SET";
    static final String TYPE_JOB_DETAILS = "JOB_DETAILS";
    static final String TYPE_SKILL_LIST = "SKILL_LIST";
    static final String NO_DATA = "无数据";
    static final String STATUS_RUNNING = "运行中";
    static final String STATUS_READY = "就绪";

    private static final Set<String> EXPORT_TYPES =
            Set.of(TYPE_ANALYSIS_SET, TYPE_JOB_DETAILS, TYPE_SKILL_LIST);
    private static final String XLSX_SUFFIX = ".xlsx";

    private final JobStructureService jobStructureService;
    private final SkillTrendService skillTrendService;
    private final ImportTaskMapper importTaskMapper;

    public AnalysisExportService(JobStructureService jobStructureService,
                                 SkillTrendService skillTrendService,
                                 ImportTaskMapper importTaskMapper) {
        this.jobStructureService = jobStructureService;
        this.skillTrendService = skillTrendService;
        this.importTaskMapper = importTaskMapper;
    }

    public ExportFile export(AnalysisExportCmd command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出参数不能为空");
        }
        String type = normalizeType(command.type());
        DashboardFilter filter = new DashboardFilter(
                DashboardFilter.parsePeriodType(command.periodType()), command.periodValue(),
                command.region(), command.industry(), command.jobFamily());

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ExcelWriter writer = EasyExcel.write(output).build();
        try {
            if (TYPE_JOB_DETAILS.equals(type)) {
                writeJobs(writer, filter, 0);
            } else if (TYPE_SKILL_LIST.equals(type)) {
                writeSkills(writer, filter, 0);
            } else {
                writeJobs(writer, filter, 0);
                writeSkills(writer, filter, 1);
            }
        } finally {
            writer.finish();
        }
        return new ExportFile("analysis-" + type + "-" + filter.periodValue() + XLSX_SUFFIX,
                output.toByteArray());
    }

    public EngineInfoVO engineInfo() {
        ImportTaskMapper.LatestAnalysis latest = importTaskMapper.findLatestAnalysis();
        Long sampleCount = latest == null ? null : importTaskMapper.countLatestAnalysisSamples();
        String status = importTaskMapper.countAnalyzingTasks() > 0 ? STATUS_RUNNING : STATUS_READY;
        return new EngineInfoVO(latest == null ? null : latest.modelVersion(), sampleCount, status);
    }

    /** 岗位明细工作表：字段与岗位需求结构分析视图一致。 */
    private void writeJobs(ExcelWriter writer, DashboardFilter filter, int sheetNo) {
        List<List<String>> head = List.of(
                List.of("岗位名称"), List.of("需求量"), List.of("同比(%)"),
                List.of("平均月薪(元)"), List.of("核心技能"), List.of("紧缺指数"), List.of("状态"));
        List<List<Object>> rows = new ArrayList<>();
        for (JobStructureVO.JobStructureItem item
                : jobStructureService.jobStructure(filter, null, null, null).jobs()) {
            rows.add(List.of(
                    text(item.jobName()),
                    String.valueOf(item.demandCount()),
                    rate(item.yoy()),
                    decimal(item.avgSalary()),
                    join(item.coreSkills()),
                    decimal1(item.scarcityIndex()),
                    text(item.scarcityStatus())));
        }
        writer.write(rows, EasyExcel.writerSheet(sheetNo, "岗位明细").head(head).build());
    }

    /** 技能清单工作表：字段与技能热度趋势分析视图一致。 */
    private void writeSkills(ExcelWriter writer, DashboardFilter filter, int sheetNo) {
        List<List<String>> head = List.of(
                List.of("技能名称"), List.of("热度指数"), List.of("同比(%)"),
                List.of("关联岗位数"), List.of("主要岗位"), List.of("课程覆盖率"), List.of("更新提示"));
        List<List<Object>> rows = new ArrayList<>();
        for (SkillTrendVO.SkillDetail item : skillTrendService.skillTrend(filter).details()) {
            rows.add(List.of(
                    text(item.tagName()),
                    decimal1(item.heatIndex()),
                    percent(item.yoy()),
                    String.valueOf(item.relatedJobCount()),
                    join(item.mainJobs()),
                    text(item.courseCoverage()),
                    text(item.updateHint())));
        }
        writer.write(rows, EasyExcel.writerSheet(sheetNo, "技能清单").head(head).build());
    }

    private static String normalizeType(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出类型不能为空");
        }
        String type = value.trim().toUpperCase(Locale.ROOT);
        if (!EXPORT_TYPES.contains(type)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导出类型不支持: " + value);
        }
        return type;
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? NO_DATA : value;
    }

    private static String rate(ChangeRate rate) {
        if (rate == null || !rate.computable() || rate.percent() == null) {
            return NO_DATA;
        }
        return String.format("%.1f", rate.percent());
    }

    private static String decimal(Double value) {
        return value == null ? NO_DATA : String.format("%.2f", value);
    }

    private static String percent(Double value) {
        return value == null ? NO_DATA : String.format("%.1f", value);
    }

    private static String decimal1(Double value) {
        return value == null ? NO_DATA : String.format("%.1f", value);
    }

    private static String join(List<String> values) {
        return values == null || values.isEmpty() ? NO_DATA : String.join(",", values);
    }

    /** 导出文件：文件名与 xlsx 字节内容。 */
    public record ExportFile(String fileName, byte[] content) {
    }
}
