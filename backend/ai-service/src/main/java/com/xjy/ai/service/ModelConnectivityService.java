package com.xjy.ai.service;

import com.xjy.ai.client.ModelHttpClient;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelConnectionTestVO;
import com.xjy.ai.security.ApiKeyCipher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * 模型连通性测试：按库中配置（含灰度验证模型）直接发起一次最小调用，不改动运行时路由状态。
 * 成功返回耗时与模型回复摘要；密钥解析失败、不可达、超时等显式返回失败原因。
 * Implements: spec.md#REQ-67；plan.md#3.2 /api/v1/admin/models/{id}/test-connection。
 */
@Service
public class ModelConnectivityService {

    private static final Logger log = LoggerFactory.getLogger(ModelConnectivityService.class);
    private static final int REPLY_MAX_LENGTH = 80;

    private final ModelConfigMapper modelConfigMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final ModelHttpClient modelHttpClient;

    public ModelConnectivityService(ModelConfigMapper modelConfigMapper, ApiKeyCipher apiKeyCipher,
                                    ModelHttpClient modelHttpClient) {
        this.modelConfigMapper = modelConfigMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.modelHttpClient = modelHttpClient;
    }

    public ModelConnectionTestVO test(long modelId) {
        ModelConfig config = modelConfigMapper.selectById(modelId);
        if (config == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型不存在：" + modelId);
        }
        if (config.getBaseUrl() == null || config.getBaseUrl().isBlank()) {
            return new ModelConnectionTestVO(modelId, false, 0L, "模型未配置 Base URL");
        }
        String apiKey;
        try {
            if (config.getApiKeyCipher() == null || config.getApiKeyCipher().isBlank()) {
                return new ModelConnectionTestVO(modelId, false, 0L, "模型未配置 API Key");
            }
            apiKey = apiKeyCipher.decrypt(config.getApiKeyCipher());
        } catch (IllegalStateException ex) {
            log.warn("模型连通性测试密钥解析失败 modelId={}", modelId, ex);
            return new ModelConnectionTestVO(modelId, false, 0L, "API Key 密文解析失败，请重新保存密钥");
        }

        AppliedModelConfig runtime = new AppliedModelConfig(modelId, config.getBaseUrl(), apiKey,
                config.getModelName(), config.getAccessType());
        long startedAt = System.currentTimeMillis();
        try {
            String reply = modelHttpClient.testConnection(runtime);
            long duration = System.currentTimeMillis() - startedAt;
            return new ModelConnectionTestVO(modelId, true, duration,
                    "连接成功，模型响应：" + truncate(reply));
        } catch (RuntimeException ex) {
            long duration = System.currentTimeMillis() - startedAt;
            log.warn("模型连通性测试失败 modelId={}, durationMs={}", modelId, duration, ex);
            return new ModelConnectionTestVO(modelId, false, duration,
                    "连接失败：" + (ex.getMessage() == null ? "未知错误" : ex.getMessage()));
        }
    }

    private static String truncate(String reply) {
        if (reply == null) {
            return "";
        }
        String trimmed = reply.trim();
        return trimmed.length() <= REPLY_MAX_LENGTH
                ? trimmed : trimmed.substring(0, REPLY_MAX_LENGTH) + "…";
    }
}
