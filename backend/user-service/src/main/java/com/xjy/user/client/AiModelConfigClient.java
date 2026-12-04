package com.xjy.user.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ai-service 内部接口客户端：复核通过后应用模型配置；非 2xx 显式失败（INV-07）。
 * Implements: plan.md#3.2 /internal/ai/model-config/apply；spec.md#REQ-74、AC-92。
 */
@Component
public class AiModelConfigClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;

    public AiModelConfigClient(RestTemplateBuilder restTemplateBuilder,
                               @Value("${xjy.ai-service.base-url:http://localhost:8082}")
                               String baseUrl) {
        this.restTemplate = restTemplateBuilder.build();
        this.baseUrl = baseUrl;
    }

    public void apply(long modelId, Map<String, Object> config) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("modelId", modelId);
        body.put("config", config == null ? Map.of() : config);
        try {
            ResponseEntity<String> response = restTemplate.postForEntity(
                    baseUrl + "/internal/ai/model-config/apply", body, String.class);
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw new IllegalStateException("模型配置应用失败：modelId=" + modelId
                        + "，HTTP " + response.getStatusCode().value());
            }
        } catch (RestClientException ex) {
            throw new IllegalStateException("模型配置应用失败：modelId=" + modelId, ex);
        }
    }
}
