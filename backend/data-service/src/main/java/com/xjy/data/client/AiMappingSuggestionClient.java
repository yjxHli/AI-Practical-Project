package com.xjy.data.client;

import com.xjy.data.model.MappingRuleVO;
import com.xjy.data.model.MappingSuggestionVO;
import com.xjy.data.model.PreMappingRequest;
import com.xjy.data.service.FieldMappingService;
import com.xjy.data.service.MappingSuggestionAdapter;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 预映射端口实现：调用 ai-service 标准接口并经适配层转换；调用失败显式抛 503 语义错误（UH-04，不返回空集合）。
 * Implements: spec.md#REQ-04、AC-77、UH-04；plan.md#3.2 /internal/ai/pre-mapping。
 */
@Component
public class AiMappingSuggestionClient implements FieldMappingService.MappingSuggestionClient {

    private final AiClient aiClient;
    private final MappingSuggestionAdapter adapter;

    public AiMappingSuggestionClient(AiClient aiClient, MappingSuggestionAdapter adapter) {
        this.aiClient = aiClient;
        this.adapter = adapter;
    }

    @Override
    public List<MappingRuleVO> suggest(List<String> headers, List<String> firstRow) {
        try {
            List<MappingSuggestionVO> response =
                    aiClient.preMapping(new PreMappingRequest(headers, firstRow));
            if (response == null) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "ai-service 预映射返回空响应");
            }
            return adapter.toRules(response);
        } catch (FeignException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "ai-service 预映射调用失败：HTTP " + ex.status());
        }
    }
}
