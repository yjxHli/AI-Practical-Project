package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 导入自动分析预览：四阶段状态由任务状态推导（不额外落表），指标口径=本批次有效记录，
 * 模型版本缺失显式 null；任务不存在 404。
 * 任务完成后调用 ai-service 的外部大模型，在传入本批次样本的同时传入课程已有知识技能点，
 * 产出技能点匹配结果与新兴技能预警；课程技能点或模型不可用时显式提示（INV-07）。
 * Implements: spec.md#REQ-06、AC-80、AC-56、REQ-18；plan.md#3.2 `/imports/tasks/{id}/analysis`（v3.47.0）。
 */
@Service
public class ImportAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(ImportAnalysisService.class);

    static final String STAGE_DONE = "DONE";
    static final String STAGE_RUNNING = "RUNNING";
    static final String STAGE_PENDING = "PENDING";
    static final String STAGE_FAILED = "FAILED";

    static final String AI_STATUS_OK = "OK";
    static final String AI_STATUS_RUNNING = "RUNNING";
    static final String AI_STATUS_NOT_READY = "NOT_READY";
    static final String AI_STATUS_NOT_RUN = "NOT_RUN";
    static final String AI_STATUS_UNAVAILABLE = "UNAVAILABLE";

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_PROCESSED = "PROCESSED";
    private static final String STATUS_ANALYZING = "ANALYZING";
    private static final String STATUS_COMPLETED = "COMPLETED";
    private static final String STATUS_FAILED = "FAILED";
    /** 未触发标签自动映射（只读预览）。 */
    private static final String AI_MAPPING_NOT_RUN = "NOT_RUN";

    private static final int TOP_SKILL_LIMIT = 6;
    private static final int AI_MESSAGE_MAX_LENGTH = 300;
    /** 传给大模型的本批次真实记录样本上限（控制提示词体积，其余以聚合统计兜底）。 */
    private static final int SAMPLE_LIMIT = 50;
    /** 传给大模型的课程技能点上限（控制提示词体积）。 */
    private static final int COURSE_SKILL_POINT_LIMIT = 200;

    private final ImportTaskMapper importTaskMapper;
    private final ImportResultMapper importResultMapper;
    private final AiClient aiClient;
    private final CourseClient courseClient;
    private final ImportTagAiMappingService importTagAiMappingService;
    private final ObjectMapper objectMapper;

    public ImportAnalysisService(ImportTaskMapper importTaskMapper,
                                 ImportResultMapper importResultMapper, AiClient aiClient,
                                 CourseClient courseClient,
                                 ImportTagAiMappingService importTagAiMappingService,
                                 ObjectMapper objectMapper) {
        this.importTaskMapper = importTaskMapper;
        this.importResultMapper = importResultMapper;
        this.aiClient = aiClient;
        this.courseClient = courseClient;
        this.importTagAiMappingService = importTagAiMappingService;
        this.objectMapper = objectMapper;
    }

    /** 只读预览：返回阶段状态与库内统计，不触发 AI（由步骤4「开始分析」显式触发）。 */
    public ImportAnalysisPreviewVO preview(long taskId) {
        return build(taskId, false, null);
    }

    /** 显式触发 AI 分析：打标未完成时拒绝；同一任务并发请求只执行一次，其余直接返回当前状态。 */
    public ImportAnalysisPreviewVO analyze(long taskId) {
        ImportTaskMapper.TaskSummary task = requireTask(taskId);
        if (!STATUS_COMPLETED.equals(task.status())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "打标分析尚未完成，请等待任务状态变为已完成后再开始 AI 分析");
        }
        if (importTaskMapper.claimAiAnalysis(taskId) == 0) {
            // 已有分析请求在执行（或刚完成），直接返回持久化结果，避免重复调用大模型。
            return build(taskId, false, null);
        }
        try {
            ImportTagAiMappingService.MappingOutcome mapping =
                    importTagAiMappingService.apply(taskId, task.taskCode());
            return build(taskId, true, mapping);
        } catch (RuntimeException ex) {
            // 异常兜底：释放 RUNNING 状态以便后续重试（保留已保存的分析结果）。
            importTaskMapper.updateAiStatus(taskId, AI_STATUS_NOT_RUN);
            throw ex;
        }
    }

    private ImportAnalysisPreviewVO build(long taskId, boolean withAi,
                                          ImportTagAiMappingService.MappingOutcome mapping) {
        ImportTaskMapper.TaskSummary task = requireTask(taskId);
        long totalRecords = importResultMapper.countBatchRecords(taskId);
        long validRecords = importResultMapper.countValidRecords(taskId);
        long effectiveRecords = importResultMapper.countEffectiveRecords(taskId);
        long skillTagTotal = importResultMapper.countDistinctTags(taskId);
        long jobCategoryCount = importResultMapper.countDistinctJobNames(taskId);
        String modelVersion = importTaskMapper.findModelVersion(taskId);
        List<ImportAnalysisPreviewVO.SkillChange> topSkills =
                importResultMapper.listTopTags(taskId, TOP_SKILL_LIMIT).stream()
                        .map(row -> new ImportAnalysisPreviewVO.SkillChange(
                                row.tagName(), row.recordCount() == null ? 0L : row.recordCount()))
                        .toList();
        double dataQualityRate = rate(validRecords, totalRecords);
        List<ImportAnalysisAiRequest.AnalysisSample> samples =
                withAi && STATUS_COMPLETED.equals(task.status())
                        ? importResultMapper.listAnalysisSamples(task.id(), SAMPLE_LIMIT).stream()
                                .map(row -> new ImportAnalysisAiRequest.AnalysisSample(
                                        row.jobName(), row.city(), row.salary(), row.jobFamily(),
                                        row.skillRequirement(), row.jobText()))
                                .toList()
                        : List.of();

        // AI 分析仅统计计算机相关有效记录，非计算机岗位不进入样本与新兴技能判断。
        AiOutcome ai;
        if (withAi) {
            ai = analyzeWithAi(task, totalRecords, effectiveRecords, jobCategoryCount,
                    skillTagTotal, dataQualityRate, modelVersion, topSkills, samples);
            persistAi(taskId, ai);
            // 回填实际模型版本后重新读取，保证本次响应展示真实版本而非旧值。
            modelVersion = importTaskMapper.findModelVersion(taskId);
        } else {
            ai = loadPersistedAi(taskId);
        }

        return new ImportAnalysisPreviewVO(task.taskCode(), task.status(),
                stages(task.status(), jobCategoryCount, skillTagTotal, modelVersion, ai),
                skillTagTotal, jobCategoryCount, dataQualityRate, modelVersion, topSkills,
                ai.analysis(), ai.status(), ai.message(),
                mapping == null ? AI_MAPPING_NOT_RUN : mapping.status(),
                mapping == null ? null : mapping.message());
    }

    private ImportTaskMapper.TaskSummary requireTask(long taskId) {
        ImportTaskMapper.TaskSummary task = importTaskMapper.findTaskById(taskId);
        if (task == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "导入任务不存在: " + taskId);
        }
        return task;
    }

    /** 读取课程已有技能点（含关联标签），供大模型判断本批次岗位的技能覆盖情况；失败由调用方显式提示。 */
    private List<ImportAnalysisAiRequest.CourseSkillPoint> loadCourseSkillPoints() {
        List<CourseSkillPointSnapshotVO> points = courseClient.skillPoints();
        if (points == null) {
            throw new IllegalStateException("课程技能点快照返回空对象");
        }
        return points.stream()
                .filter(Objects::nonNull)
                .filter(point -> point.pointName() != null && !point.pointName().isBlank())
                .limit(COURSE_SKILL_POINT_LIMIT)
                .map(point -> new ImportAnalysisAiRequest.CourseSkillPoint(
                        point.courseName(), point.moduleName(), point.pointName(),
                        point.tags() == null ? List.of() : point.tags()))
                .toList();
    }

    /** 任务完成后调用外部大模型分析（输入=聚合统计+真实记录样本）；未完成/无有效记录/模型不可用时显式记录状态。 */
    private AiOutcome analyzeWithAi(ImportTaskMapper.TaskSummary task, long totalRecords,
                                    long validRecords, long jobCategoryCount, long skillTagTotal,
                                    double dataQualityRate, String modelVersion,
                                    List<ImportAnalysisPreviewVO.SkillChange> topSkills,
                                    List<ImportAnalysisAiRequest.AnalysisSample> samples) {
        if (!STATUS_COMPLETED.equals(task.status())) {
            return new AiOutcome(null, AI_STATUS_NOT_READY, null, null, null, null, null);
        }
        if (validRecords == 0) {
            return new AiOutcome(null, AI_STATUS_UNAVAILABLE,
                    "本批次无计算机相关有效记录，无法执行 AI 分析",
                    null, null, null, null);
        }
        long newSkillCount = importResultMapper.countNewSkillTags(task.id());
        long newJobFamilyCount = importResultMapper.countNewJobFamilies(task.id());
        List<ImportAnalysisAiRequest.CourseSkillPoint> courseSkillPoints;
        try {
            courseSkillPoints = loadCourseSkillPoints();
        } catch (RuntimeException ex) {
            log.warn("导入自动分析读取课程技能点失败 taskCode={}", task.taskCode(), ex);
            return new AiOutcome(null, AI_STATUS_UNAVAILABLE,
                    truncate("课程技能点数据不可用：" + (ex.getMessage() == null ? "未知错误"
                            : ex.getMessage())), null, null, null, null);
        }
        try {
            ImportAnalysisAiResult result = aiClient.analyzeImport(new ImportAnalysisAiRequest(
                    task.taskCode(), totalRecords, validRecords, jobCategoryCount, skillTagTotal,
                    newSkillCount, newJobFamilyCount, dataQualityRate, modelVersion,
                    topSkills.stream()
                            .map(skill -> new ImportAnalysisAiRequest.SkillFrequency(
                                    skill.skillName(), skill.recordCount()))
                            .toList(),
                    samples, courseSkillPoints));
            if (result == null) {
                return new AiOutcome(null, AI_STATUS_UNAVAILABLE, "AI 分析返回空结果",
                        null, null, null, null);
            }
            if (result.modelVersion() != null && !result.modelVersion().isBlank()) {
                importTaskMapper.updateModelVersion(task.id(), result.modelVersion().trim());
            }
            List<ImportAnalysisPreviewVO.SkillHeatChange> changes = result.skillChanges() == null
                    ? List.of()
                    : result.skillChanges().stream()
                    .map(change -> new ImportAnalysisPreviewVO.SkillHeatChange(
                            change.skillName(), change.growthPct()))
                    .toList();
            List<ImportAnalysisPreviewVO.MatchedSkillPoint> matched = result.matchedSkillPoints() == null
                    ? List.of()
                    : result.matchedSkillPoints().stream()
                    .map(point -> new ImportAnalysisPreviewVO.MatchedSkillPoint(
                            point.pointName(), point.courseName(), point.evidence()))
                    .toList();
            return new AiOutcome(new ImportAnalysisPreviewVO.AiAnalysis(
                    result.summary(),
                    newSkillCount,
                    result.emergingSkills() == null ? List.of() : result.emergingSkills(),
                    matched,
                    result.confidencePct(),
                    result.confidenceBenchmarkGapPp(),
                    newJobFamilyCount,
                    changes), AI_STATUS_OK, null,
                    result.jobStandardizationDetail(), result.skillExtractionDetail(),
                    result.heatAnalysisDetail(), result.trendPredictionDetail());
        } catch (RuntimeException ex) {
            log.warn("导入自动分析调用 AI 服务失败 taskCode={}", task.taskCode(), ex);
            return new AiOutcome(null, AI_STATUS_UNAVAILABLE,
                    truncate("AI 分析暂不可用：" + (ex.getMessage() == null ? "未知错误"
                            : ex.getMessage())), null, null, null, null);
        }
    }

    /**
     * 阶段状态按任务状态推导；任务完成且 AI 分析可用时，四阶段结论（detail）由大模型基于本批次表格样本产出；
     * 模型不可用时回退到库内统计事实并在 aiStatus/aiMessage 显式提示（不伪造 AI 结论）。
     */
    private static List<ImportAnalysisPreviewVO.Stage> stages(String status, long jobCategoryCount,
                                                              long skillTagTotal,
                                                              String modelVersion, AiOutcome ai) {
        String normalize = STATUS_PENDING.equals(status) ? STAGE_PENDING : STAGE_DONE;
        String extract = switch (status) {
            case STATUS_ANALYZING -> STAGE_RUNNING;
            case STATUS_COMPLETED -> STAGE_DONE;
            case STATUS_FAILED -> STAGE_FAILED;
            default -> STAGE_PENDING;
        };
        String heat = STATUS_COMPLETED.equals(status) ? STAGE_DONE : STAGE_PENDING;
        String predict = STATUS_COMPLETED.equals(status) ? STAGE_DONE : STAGE_PENDING;
        List<ImportAnalysisPreviewVO.Stage> stages = new ArrayList<>(4);
        stages.add(new ImportAnalysisPreviewVO.Stage("NORMALIZE", "岗位标准化", normalize,
                detailOr(ai.normalizeDetail(), "岗位类别 " + jobCategoryCount + " 类")));
        stages.add(new ImportAnalysisPreviewVO.Stage("SKILL_EXTRACT", "技能抽取", extract,
                detailOr(ai.extractDetail(), skillTagTotal + " 个标签")));
        stages.add(new ImportAnalysisPreviewVO.Stage("HEAT", "热度计算", heat,
                detailOr(ai.heatDetail(),
                        modelVersion == null ? "模型版本未记录" : "模型版本 " + modelVersion)));
        stages.add(new ImportAnalysisPreviewVO.Stage("PREDICT", "趋势预测", predict,
                detailOr(ai.predictDetail(), "详见岗位与技能分析")));
        return stages;
    }

    private static String detailOr(String aiDetail, String fallback) {
        return aiDetail == null || aiDetail.isBlank() ? fallback : aiDetail.trim();
    }

    /** 质量率=有效记录/总记录，保留 1 位小数；分母 0 显式 0.0。 */
    private static double rate(long part, long total) {
        if (total <= 0) {
            return 0.0;
        }
        return BigDecimal.valueOf(part * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= AI_MESSAGE_MAX_LENGTH
                ? message : message.substring(0, AI_MESSAGE_MAX_LENGTH);
    }

    /** 持久化 AI 分析状态与结果，避免页面刷新/切换任务后丢失并重复调用模型。 */
    private void persistAi(long taskId, AiOutcome ai) {
        if (AI_STATUS_NOT_RUN.equals(ai.status()) || AI_STATUS_NOT_READY.equals(ai.status())) {
            return;
        }
        try {
            String json = ai.analysis() == null ? null : objectMapper.writeValueAsString(ai.analysis());
            importTaskMapper.updateAiAnalysis(taskId, ai.status(), truncate(ai.message()), json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("AI 分析结果序列化失败", ex);
        }
    }

    /** 读取已持久化的 AI 分析结果；未分析过返回 NOT_RUN。 */
    private AiOutcome loadPersistedAi(long taskId) {
        ImportTaskMapper.AnalysisResultRow row = importTaskMapper.findAiAnalysis(taskId);
        if (row == null || row.aiStatus() == null || AI_STATUS_NOT_RUN.equals(row.aiStatus())) {
            return new AiOutcome(null, AI_STATUS_NOT_RUN, null, null, null, null, null);
        }
        ImportAnalysisPreviewVO.AiAnalysis analysis = null;
        if (row.aiAnalysisJson() != null && !row.aiAnalysisJson().isBlank()) {
            try {
                analysis = objectMapper.readValue(row.aiAnalysisJson(),
                        ImportAnalysisPreviewVO.AiAnalysis.class);
            } catch (JsonProcessingException ex) {
                log.warn("已保存的 AI 分析结果解析失败 taskId={}", taskId, ex);
                return new AiOutcome(null, AI_STATUS_UNAVAILABLE,
                        "已保存的 AI 分析结果解析失败，请重新分析", null, null, null, null);
            }
        }
        return new AiOutcome(analysis, row.aiStatus(), row.aiMessage(),
                null, null, null, null);
    }

    private record AiOutcome(ImportAnalysisPreviewVO.AiAnalysis analysis, String status,
                             String message, String normalizeDetail, String extractDetail,
                             String heatDetail, String predictDetail) {
    }
}
