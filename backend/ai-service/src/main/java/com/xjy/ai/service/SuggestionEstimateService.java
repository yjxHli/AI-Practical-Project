package com.xjy.ai.service;

import com.xjy.ai.model.EstimateRequest;
import com.xjy.ai.model.EstimateVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

/**
 * 建议生成预估：按样本量与建议范围估算建议条数与耗时，供生成前提示（AC-24）。
 * 估算规则（技术实现约定，plan v3.26.0）：每 50 条有效职位样本、每个建议范围产出 1 条建议；
 * 耗时 = max(5, 条数 × 2) 秒；样本为 0 时条数与耗时为 0（不伪造）。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/internal/ai/estimate`。
 */
@Service
public class SuggestionEstimateService {

    static final long SAMPLE_PER_SUGGESTION = 50;
    static final long SECONDS_PER_SUGGESTION = 2;
    static final long MIN_DURATION_SECONDS = 5;
    private static final Set<String> SCOPE_CODES = Set.of("DIRECTION", "COURSE_CONTENT",
            "SKILL_POINT");

    public EstimateVO estimate(EstimateRequest request) {
        if (request == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "预估请求不能为空");
        }
        if (request.sampleSize() < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "样本量不能为负数");
        }
        List<String> scopes = request.scopes();
        if (scopes == null || scopes.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "建议范围不能为空");
        }
        for (String scope : scopes) {
            if (scope == null || !SCOPE_CODES.contains(scope.trim().toUpperCase())) {
                throw new ApiException(ErrorCode.PARAM_INVALID,
                        "建议范围仅支持 DIRECTION/COURSE_CONTENT/SKILL_POINT: " + scope);
            }
        }
        if (request.sampleSize() == 0) {
            return new EstimateVO(0, 0, 0);
        }
        long perScope = (request.sampleSize() + SAMPLE_PER_SUGGESTION - 1) / SAMPLE_PER_SUGGESTION;
        long estimatedCount = perScope * scopes.size();
        long duration = Math.max(MIN_DURATION_SECONDS, estimatedCount * SECONDS_PER_SUGGESTION);
        return new EstimateVO(estimatedCount, duration, request.sampleSize());
    }
}
