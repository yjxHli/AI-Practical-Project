package com.xjy.ai.controller;

import com.xjy.ai.model.AnnualConclusionRequest;
import com.xjy.ai.model.AnnualConclusionVO;
import com.xjy.ai.model.EstimateRequest;
import com.xjy.ai.model.EstimateVO;
import com.xjy.ai.model.MappingSuggestionVO;
import com.xjy.ai.model.PredictYearsRequest;
import com.xjy.ai.model.PredictYearsVO;
import com.xjy.ai.model.PreMappingRequest;
import com.xjy.ai.model.PredictionRequest;
import com.xjy.ai.model.PredictionVO;
import com.xjy.ai.model.ImportAnalysisRequest;
import com.xjy.ai.model.ImportAnalysisResultVO;
import com.xjy.ai.model.OverviewAnalysisRequest;
import com.xjy.ai.model.SkillTagMappingRequest;
import com.xjy.ai.model.SkillTagMappingVO;
import com.xjy.ai.service.AnnualConclusionAiService;
import com.xjy.ai.service.ImportAnalysisAiService;
import com.xjy.ai.service.PredictionAiService;
import com.xjy.ai.service.PreMappingService;
import com.xjy.ai.service.PredictYearsService;
import com.xjy.ai.service.SkillTagMappingService;
import com.xjy.ai.service.SuggestionEstimateService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * ai-service 内部接口（不经网关）：字段预映射与统计时序需求预测。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping、/internal/ai/predict-demand；
 * spec.md#REQ-04、AC-77、REQ-72、AC-98。
 */
@RestController
@RequestMapping("/internal/ai")
public class InternalAiController {

    private final PreMappingService preMappingService;
    private final PredictionAiService predictionAiService;
    private final PredictYearsService predictYearsService;
    private final SuggestionEstimateService suggestionEstimateService;
    private final ImportAnalysisAiService importAnalysisAiService;
    private final SkillTagMappingService skillTagMappingService;
    private final AnnualConclusionAiService annualConclusionAiService;

    public InternalAiController(PreMappingService preMappingService,
                                PredictionAiService predictionAiService,
                                PredictYearsService predictYearsService,
                                SuggestionEstimateService suggestionEstimateService,
                                ImportAnalysisAiService importAnalysisAiService,
                                SkillTagMappingService skillTagMappingService,
                                AnnualConclusionAiService annualConclusionAiService) {
        this.preMappingService = preMappingService;
        this.predictionAiService = predictionAiService;
        this.predictYearsService = predictYearsService;
        this.suggestionEstimateService = suggestionEstimateService;
        this.importAnalysisAiService = importAnalysisAiService;
        this.skillTagMappingService = skillTagMappingService;
        this.annualConclusionAiService = annualConclusionAiService;
    }

    @PostMapping("/pre-mapping")
    public List<MappingSuggestionVO> preMapping(@RequestBody PreMappingRequest request) {
        return preMappingService.preMapping(request.headers(), request.firstRow());
    }

    /** 人才需求预测：样本不足显式 400（数据不足），不返回伪造预测值。 */
    @PostMapping("/predict-demand")
    public PredictionVO predictDemand(@RequestBody PredictionRequest request) {
        return predictionAiService.predict(request);
    }

    /** 趋势预测年份推断：序列不足显式 400；成功返回下一周期合计值。 */
    @PostMapping("/predict-years")
    public PredictYearsVO predictYears(@RequestBody PredictYearsRequest request) {
        return predictYearsService.predict(request);
    }

    /** 建议生成预估：返回预计条数/耗时/样本量（生成前提示，AC-24）。 */
    @PostMapping("/estimate")
    public EstimateVO estimate(@RequestBody EstimateRequest request) {
        return suggestionEstimateService.estimate(request);
    }

    /** 导入自动分析：调用外部大模型产出摘要/新兴技能/置信度/技能热度变化。 */
    @PostMapping("/analyze-import")
    public ImportAnalysisResultVO analyzeImport(@RequestBody ImportAnalysisRequest request) {
        return importAnalysisAiService.analyze(request);
    }

    /** 导入阶段技能标签 AI 自动映射：返回标准标签 id 与 0~1 置信度，无法判定时为 null。 */
    @PostMapping("/map-skill-tags")
    public List<SkillTagMappingVO> mapSkillTags(@RequestBody SkillTagMappingRequest request) {
        return skillTagMappingService.mapSkillTags(request);
    }

    /** 看板/岗位与技能分析洞察：按当期筛选统计调用外部大模型。 */
    @PostMapping("/analyze-overview")
    public ImportAnalysisResultVO analyzeOverview(@RequestBody OverviewAnalysisRequest request) {
        return importAnalysisAiService.analyzeOverview(request);
    }

    /** 年度关键结论：根据年度统计摘要生成 3~5 条结论。 */
    @PostMapping("/annual-conclusions")
    public List<AnnualConclusionVO> annualConclusions(@RequestBody AnnualConclusionRequest request) {
        return annualConclusionAiService.generate(request);
    }
}
