package com.xjy.ai.service;

import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.model.AnnualConclusionRequest;
import com.xjy.ai.model.AnnualConclusionVO;
import com.xjy.ai.model.AiTaskKind;
import com.xjy.ai.mq.TaggingModelClient;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 年度关键结论生成：路由已启用模型，把年度统计摘要交给外部大模型产出 3~5 条结论。
 * 模型不可用、输出缺失/非法 JSON 显式 503，不返回伪造结论。
 * Implements: spec.md#REQ-59、AC-61；plan.md#3.2 `/internal/ai/annual-conclusions`。
 */
@Service
public class AnnualConclusionAiService {

    private final ModelRouteService modelRouteService;
    private final ModelHttpClient modelHttpClient;
    private final QuotaGuard quotaGuard;

    public AnnualConclusionAiService(ModelRouteService modelRouteService,
                                     ModelHttpClient modelHttpClient,
                                     QuotaGuard quotaGuard) {
        this.modelRouteService = modelRouteService;
        this.modelHttpClient = modelHttpClient;
        this.quotaGuard = quotaGuard;
    }

    public List<AnnualConclusionVO> generate(AnnualConclusionRequest request) {
        if (request == null || request.dataSummary() == null || request.dataSummary().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "年度关键结论生成数据不能为空");
        }
        Long selected = modelRouteService.selectModel();
        if (selected == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "未配置可用的 AI 模型，无法生成年度关键结论");
        }
        long modelId = selected;
        quotaGuard.checkAllowed(AiTaskKind.CORE, modelId);
        long startedAt = System.currentTimeMillis();
        try {
            TaggingModelClient.CallResult<List<ModelHttpClient.AnnualConclusion>> result =
                    modelHttpClient.generateAnnualConclusions(modelId, request.dataSummary());
            modelRouteService.recordResult(modelId, true, System.currentTimeMillis() - startedAt);
            if (result.tokenUsage() > 0) {
                quotaGuard.recordUsage(modelId, result.tokenUsage());
            }
            return result.value().stream()
                    .map(item -> new AnnualConclusionVO(item.conclusion(),
                            item.supportMetric(), item.jumpRef()))
                    .toList();
        } catch (RuntimeException ex) {
            modelRouteService.recordResult(modelId, false, System.currentTimeMillis() - startedAt);
            if (ex instanceof ApiException apiException) {
                throw apiException;
            }
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "年度关键结论生成失败：" + (ex.getMessage() == null ? "未知错误"
                            : ex.getMessage()));
        }
    }
}
