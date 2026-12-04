package com.xjy.ai.service;

import com.xjy.ai.model.AppliedModelConfig;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 模型运行时配置注册表：复核通过后由 apply 写入，供后续模型路由/调用读取。
 * Implements: plan.md#3.2 /internal/ai/model-config/apply；spec.md#REQ-74、AC-92。
 */
@Component
public class ModelRuntimeRegistry {

    private final Map<Long, AppliedModelConfig> applied = new ConcurrentHashMap<>();

    public void register(AppliedModelConfig config) {
        applied.put(config.modelId(), config);
    }

    public void unregister(long modelId) {
        applied.remove(modelId);
    }

    public AppliedModelConfig find(long modelId) {
        return applied.get(modelId);
    }
}
