package com.xjy.data.client;

import com.xjy.data.model.AiPredictionResponse;
import com.xjy.data.model.AnnualConclusionAiRequest;
import com.xjy.data.model.AnnualConclusionAiResult;
import com.xjy.data.model.EstimateRequest;
import com.xjy.data.model.EstimateVO;
import com.xjy.data.model.ImportAnalysisAiRequest;
import com.xjy.data.model.ImportAnalysisAiResult;
import com.xjy.data.model.MappingSuggestionVO;
import com.xjy.data.model.OverviewAiRequest;
import com.xjy.data.model.PredictYearsRequest;
import com.xjy.data.model.PredictYearsVO;
import com.xjy.data.model.PreMappingRequest;
import com.xjy.data.model.PredictionRequest;
import com.xjy.data.model.SkillTagMappingAiRequest;
import com.xjy.data.model.SkillTagMappingAiResult;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * ai-service 内部接口客户端（OpenFeign，不经网关）。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping、/internal/ai/estimate、#5.1 OpenFeign 契约；
 * spec.md#REQ-04、AC-77、REQ-19、AC-24。
 */
@FeignClient(name = "ai-service")
public interface AiClient {

    @PostMapping("/internal/ai/pre-mapping")
    List<MappingSuggestionVO> preMapping(@RequestBody PreMappingRequest request);

    @PostMapping("/internal/ai/predict-demand")
    AiPredictionResponse predictDemand(@RequestBody PredictionRequest request);

    @PostMapping("/internal/ai/predict-years")
    PredictYearsVO predictYears(@RequestBody PredictYearsRequest request);

    @PostMapping("/internal/ai/estimate")
    EstimateVO estimate(@RequestBody EstimateRequest request);

    /** 导入自动分析：调用外部大模型产出摘要/新兴技能/置信度/技能热度变化。 */
    @PostMapping("/internal/ai/analyze-import")
    ImportAnalysisAiResult analyzeImport(@RequestBody ImportAnalysisAiRequest request);

    /** 看板/分析页洞察：按当期筛选统计调用外部大模型。 */
    @PostMapping("/internal/ai/analyze-overview")
    ImportAnalysisAiResult analyzeOverview(@RequestBody OverviewAiRequest request);

    /** 导入阶段技能标签自动映射：返回标准标签 id 与 0~1 置信度，无法判定时 id 为空。 */
    @PostMapping("/internal/ai/map-skill-tags")
    List<SkillTagMappingAiResult> mapSkillTags(@RequestBody SkillTagMappingAiRequest request);

    /** 年度关键结论：根据年度统计摘要生成 3~5 条结论。 */
    @PostMapping("/internal/ai/annual-conclusions")
    List<AnnualConclusionAiResult> generateAnnualConclusions(
            @RequestBody AnnualConclusionAiRequest request);
}
