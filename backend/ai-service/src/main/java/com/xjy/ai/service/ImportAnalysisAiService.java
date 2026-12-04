package com.xjy.ai.service;

import com.xjy.ai.client.ModelCallException;
import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.mapper.AiCallLogMapper;
import com.xjy.ai.model.AiCallLog;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.model.ImportAnalysisRequest;
import com.xjy.ai.model.ImportAnalysisResultVO;
import com.xjy.ai.model.OverviewAnalysisRequest;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.function.LongFunction;

/**
 * 导入数据自动分析：路由选择已启用模型，调用外部大模型产出结构化分析。
 * 失败显式抛出并记录诊断（模型/耗时/错误码），不返回伪造分析结果。
 * Implements: spec.md#REQ-06、INV-07；plan.md#3.2 /internal/ai/analyze-import。
 */
@Service
public class ImportAnalysisAiService {

    private static final Logger log = LoggerFactory.getLogger(ImportAnalysisAiService.class);
    private static final int DIGEST_MAX_LENGTH = 500;
    private static final int ERROR_MESSAGE_MAX_LENGTH = 1000;

    private final ModelRouteService modelRouteService;
    private final ModelHttpClient modelHttpClient;
    private final QuotaGuard quotaGuard;
    private final AiCallLogMapper aiCallLogMapper;
    private final Clock clock;

    public ImportAnalysisAiService(ModelRouteService modelRouteService,
                                   ModelHttpClient modelHttpClient, QuotaGuard quotaGuard,
                                   AiCallLogMapper aiCallLogMapper, Clock clock) {
        this.modelRouteService = modelRouteService;
        this.modelHttpClient = modelHttpClient;
        this.quotaGuard = quotaGuard;
        this.aiCallLogMapper = aiCallLogMapper;
        this.clock = clock;
    }

    public ImportAnalysisResultVO analyze(ImportAnalysisRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导入分析请求不能为空");
        }
        String dataSummary = summary(request);
        return execute("IMPORT_ANALYSIS", "导入数据分析", request.taskCode(),
                digest(request), modelId -> modelHttpClient.analyzeImportData(modelId, dataSummary));
    }

    public ImportAnalysisResultVO analyzeOverview(OverviewAnalysisRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "看板分析请求不能为空");
        }
        String dataSummary = summary(request);
        return execute("OVERVIEW_ANALYSIS", "看板与技能洞察",
                "OVERVIEW-" + nullToEmpty(request.periodLabel()), dataSummary,
                modelId -> modelHttpClient.analyzeOverviewData(modelId, dataSummary));
    }

    private ImportAnalysisResultVO execute(String taskType, String taskLabel, String bizRef,
                                           String digest,
                                           LongFunction<TaggingModelClient.CallResult<
                                                   ImportAnalysisResultVO>> invocation) {
        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置可用的 AI 模型，无法执行" + taskLabel);
        }
        long modelId = selected;
        quotaGuard.checkAllowed(AiTaskKind.CORE, modelId);

        long startedAt = clock.millis();
        try {
            TaggingModelClient.CallResult<ImportAnalysisResultVO> result =
                    invocation.apply(modelId);
            long duration = clock.millis() - startedAt;
            modelRouteService.recordResult(modelId, true, duration);
            if (result.tokenUsage() > 0) {
                quotaGuard.recordUsage(modelId, result.tokenUsage());
            }
            saveDiagnostic(taskType, bizRef, modelId, digest, duration, "SUCCESS", null, null);
            return result.value();
        } catch (RuntimeException ex) {
            long duration = clock.millis() - startedAt;
            modelRouteService.recordResult(modelId, false, duration);
            saveDiagnostic(taskType, bizRef, modelId, digest, duration, "FAILURE",
                    errorCodeOf(ex), ex.getMessage());
            throw ex;
        }
    }

    /** 组装给大模型的本批次统计摘要 + 真实记录样本（岗位/城市/薪资/岗位族/技能要求/描述摘要）。 */
    private static String summary(ImportAnalysisRequest request) {
        StringBuilder text = new StringBuilder()
                .append("taskCode=").append(nullToEmpty(request.taskCode()))
                .append(", 总记录=").append(request.totalRecords())
                .append(", 有效记录=").append(request.validRecords())
                .append(", 数据质量率=").append(request.dataQualityRate()).append('%')
                .append(", 岗位类别=").append(request.jobCategoryCount())
                .append(", 技能标签=").append(request.skillTagTotal())
                .append(", 新增技能=").append(request.newSkillCount())
                .append(", 新增岗位族=").append(request.newJobFamilyCount())
                .append(", 模型版本=").append(nullToEmpty(request.modelVersion()))
                .append(", 热门技能=");
        List<ImportAnalysisRequest.SkillFrequency> skills = request.topSkills() == null
                ? List.of() : request.topSkills();
        for (int index = 0; index < skills.size(); index++) {
            ImportAnalysisRequest.SkillFrequency skill = skills.get(index);
            if (skill == null || skill.skillName() == null || skill.skillName().isBlank()) {
                continue;
            }
            if (index > 0) {
                text.append("、");
            }
            text.append(skill.skillName().trim()).append('(').append(skill.recordCount()).append(')');
        }
        List<ImportAnalysisRequest.AnalysisSample> samples = request.samples() == null
                ? List.of() : request.samples();
        List<ImportAnalysisRequest.CourseSkillPoint> courseSkillPoints =
                request.courseSkillPoints() == null ? List.of() : request.courseSkillPoints();
        text.append("。课程已有技能点（共 ").append(courseSkillPoints.size()).append(" 个）：");
        for (int index = 0; index < courseSkillPoints.size(); index++) {
            ImportAnalysisRequest.CourseSkillPoint point = courseSkillPoints.get(index);
            if (point == null) {
                continue;
            }
            text.append("\n").append(index + 1).append(") 课程=").append(nullToEmpty(point.courseName()))
                    .append(", 模块=").append(nullToEmpty(point.moduleName()))
                    .append(", 技能点=").append(nullToEmpty(point.pointName()))
                    .append(", 关联标签=").append(point.tags() == null ? ""
                            : String.join("、", point.tags()));
        }
        text.append("。本批次记录样本（共 ").append(samples.size()).append(" 条）：");
        for (int index = 0; index < samples.size(); index++) {
            ImportAnalysisRequest.AnalysisSample sample = samples.get(index);
            if (sample == null) {
                continue;
            }
            text.append("\n").append(index + 1).append(") 岗位=").append(nullToEmpty(sample.jobName()))
                    .append(", 城市=").append(nullToEmpty(sample.city()))
                    .append(", 薪资=").append(nullToEmpty(sample.salary()))
                    .append(", 岗位族=").append(nullToEmpty(sample.jobFamily()))
                    .append(", 技能要求=").append(nullToEmpty(sample.skillRequirement()))
                    .append(", 岗位描述=").append(nullToEmpty(sample.jobText()));
        }
        return text.toString();
    }

    /** 组装给大模型的当期岗位与技能统计摘要。 */
    private static String summary(OverviewAnalysisRequest request) {
        StringBuilder text = new StringBuilder()
                .append("周期=").append(nullToEmpty(request.periodLabel()))
                .append(", 有效岗位=").append(request.totalJobs())
                .append(", 技能标签=").append(request.skillTagTotal())
                .append(", 新增技能=").append(request.newSkillCount())
                .append(", 热门技能=");
        List<OverviewAnalysisRequest.SkillFrequency> skills = request.topSkills() == null
                ? List.of() : request.topSkills();
        for (int index = 0; index < skills.size(); index++) {
            OverviewAnalysisRequest.SkillFrequency skill = skills.get(index);
            if (skill == null || skill.skillName() == null || skill.skillName().isBlank()) {
                continue;
            }
            if (index > 0) {
                text.append("、");
            }
            text.append(skill.skillName().trim())
                    .append("(频次=").append(skill.recordCount())
                    .append(", 热度=").append(skill.heatIndex())
                    .append(", 同比=").append(skill.growthPct()).append("%)");
        }
        return text.toString();
    }

    private void saveDiagnostic(String taskType, String bizRef, long modelId, String digest,
                                long duration, String status, String errorCode,
                                String errorMessage) {
        AiCallLog callLog = new AiCallLog();
        callLog.setTaskType(taskType);
        callLog.setBizRef(bizRef);
        callLog.setModelId(modelId);
        callLog.setRequestDigest(truncate(digest, DIGEST_MAX_LENGTH));
        callLog.setDurationMs(Math.toIntExact(duration));
        callLog.setCallStatus(status);
        callLog.setErrorCode(errorCode);
        callLog.setErrorMessage(truncate(errorMessage, ERROR_MESSAGE_MAX_LENGTH));
        try {
            aiCallLogMapper.insert(callLog);
        } catch (RuntimeException ex) {
            ImportAnalysisAiService.log.error("AI 分析诊断记录写入失败 bizRef={}", bizRef, ex);
        }
    }

    private static String digest(ImportAnalysisRequest request) {
        return "taskCode=" + nullToEmpty(request.taskCode())
                + ", validRecords=" + request.validRecords()
                + ", skillTagTotal=" + request.skillTagTotal()
                + ", jobCategoryCount=" + request.jobCategoryCount();
    }

    private static String errorCodeOf(RuntimeException ex) {
        if (ex instanceof ModelCallException modelCallException) {
            return modelCallException.getErrorCode();
        }
        return ex instanceof ApiException apiException
                ? apiException.getErrorCode().getCode() : "AI_CALL_FAILED";
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }
}
