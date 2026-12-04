package com.xjy.data.service;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.EstimateRequest;
import com.xjy.data.model.EstimateVO;
import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 建议生成前预估：按分析周期统计有效职位样本量，调用 ai-service 估算建议条数与耗时。
 * 参数校验与生成接口共用 {@link SuggestionCommands}；ai-service 不可用显式 503（UH-17）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`、`/internal/ai/estimate`。
 */
@Service
public class SuggestionPreCheckService {

    private final StatsMapper statsMapper;
    private final AiClient aiClient;

    public SuggestionPreCheckService(StatsMapper statsMapper, AiClient aiClient) {
        this.statsMapper = statsMapper;
        this.aiClient = aiClient;
    }

    public EstimateVO preCheck(SuggestionGenCmd command) {
        DashboardFilter filter = SuggestionCommands.toFilter(command);
        List<String> scopes = SuggestionCommands.scopes(command);
        long sampleSize = statsMapper.countJobs(new StatsCriteria(Scope.EFFECTIVE_JOB,
                filter.periodStart(), filter.periodEnd(), null, null, null));
        try {
            return aiClient.estimate(new EstimateRequest(sampleSize, scopes));
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "AI 预估服务不可用，请稍后重试");
        }
    }
}
