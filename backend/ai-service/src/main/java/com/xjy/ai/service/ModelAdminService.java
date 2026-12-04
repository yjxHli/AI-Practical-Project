package com.xjy.ai.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.ApplyModelConfigCommand;
import com.xjy.ai.model.ModelCommand;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelQuota;
import com.xjy.ai.model.ModelVO;
import com.xjy.ai.security.ApiKeyCipher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

/**
 * 模型接入管理：新增（Key AES 密文存储、进入灰度验证）/修改（Key 留空不改）/启停/删除/回显不含 Key；
 * 复核通过后应用配置到运行时，失败显式抛出（AC-92 生效失败不回退由复核编排负责）。
 * 删除口径（2026-12-02 用户裁决）：模型配置与其配额一并删除，调用日志保留用于追溯。
 * Implements: spec.md#REQ-67、AC-69、REQ-74、AC-92；plan.md#3.2 /api/v1/admin/models、
 * /internal/ai/model-config/apply；db-design.md#TABLE-08 model_config、#TABLE-10 model_quota。
 */
@Service
public class ModelAdminService {

    private static final Logger log = LoggerFactory.getLogger(ModelAdminService.class);
    private static final String STATUS_GREY = "GREY";
    private static final String STATUS_ENABLED = "ENABLED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String ACCESS_API = "API";
    private static final String ACCESS_LOCAL = "LOCAL";

    private final ModelConfigMapper modelConfigMapper;
    private final ApiKeyCipher apiKeyCipher;
    private final ModelRuntimeRegistry modelRuntimeRegistry;
    private final ModelQuotaMapper modelQuotaMapper;
    private final ModelRouteService modelRouteService;

    public ModelAdminService(ModelConfigMapper modelConfigMapper, ApiKeyCipher apiKeyCipher,
                             ModelRuntimeRegistry modelRuntimeRegistry,
                             ModelQuotaMapper modelQuotaMapper, ModelRouteService modelRouteService) {
        this.modelConfigMapper = modelConfigMapper;
        this.apiKeyCipher = apiKeyCipher;
        this.modelRuntimeRegistry = modelRuntimeRegistry;
        this.modelQuotaMapper = modelQuotaMapper;
        this.modelRouteService = modelRouteService;
    }

    public List<ModelVO> list() {
        return modelConfigMapper.selectList(null).stream().map(ModelAdminService::toVO).toList();
    }

    /** 新增模型：Key 密文落库，状态默认灰度验证（AC-69）。 */
    public ModelVO create(ModelCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "模型参数不能为空");
        }
        String modelName = requireText(command.modelName(), "模型名称");
        String provider = requireText(command.provider(), "服务商");
        String accessType = normalizeAccessType(command.accessType());
        String baseUrl = requireText(command.baseUrl(), "Base URL");
        String apiKey = requireText(command.apiKey(), "API Key");

        ModelConfig entity = new ModelConfig();
        entity.setModelName(modelName);
        entity.setProvider(provider);
        entity.setAccessType(accessType);
        entity.setBaseUrl(baseUrl);
        entity.setApiKeyCipher(apiKeyCipher.encrypt(apiKey));
        entity.setStatus(STATUS_GREY);
        entity.setRemark(trimToNull(command.remark()));
        modelConfigMapper.insert(entity);
        return toVO(entity);
    }

    /** 修改模型：Key 留空不覆盖原密文（保存后不可回显）。 */
    public ModelVO update(long modelId, ModelCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "模型参数不能为空");
        }
        ModelConfig entity = requireModel(modelId);
        entity.setModelName(requireText(command.modelName(), "模型名称"));
        entity.setProvider(requireText(command.provider(), "服务商"));
        entity.setAccessType(normalizeAccessType(command.accessType()));
        entity.setBaseUrl(requireText(command.baseUrl(), "Base URL"));
        if (command.apiKey() != null && !command.apiKey().isBlank()) {
            entity.setApiKeyCipher(apiKeyCipher.encrypt(command.apiKey().trim()));
        }
        entity.setRemark(trimToNull(command.remark()));
        modelConfigMapper.updateById(entity);
        if (STATUS_ENABLED.equals(entity.getStatus())) {
            registerRuntime(entity);
        }
        return toVO(entity);
    }

    public void changeStatus(long modelId, String action) {
        ModelConfig entity = requireModel(modelId);
        String normalized = action == null ? "" : action.trim().toUpperCase(Locale.ROOT);
        entity.setStatus(switch (normalized) {
            case "ENABLE" -> STATUS_ENABLED;
            case "DISABLE" -> STATUS_DISABLED;
            default -> throw new ApiException(ErrorCode.PARAM_INVALID,
                    "不支持的模型状态操作：" + action);
        });
        modelConfigMapper.updateById(entity);
        if (STATUS_ENABLED.equals(entity.getStatus())) {
            registerRuntime(entity);
        } else {
            modelRuntimeRegistry.unregister(modelId);
        }
    }

    /**
     * 删除模型：模型配置与配额一并物理删除，调用日志（ai_call_log）保留用于追溯；
     * 同时移出运行时并失效路由缓存，避免残留模型 ID 继续参与路由选择。
     */
    @Transactional
    public void delete(long modelId) {
        requireModel(modelId);
        modelQuotaMapper.delete(new LambdaQueryWrapper<ModelQuota>()
                .eq(ModelQuota::getModelId, modelId));
        modelConfigMapper.deleteById(modelId);
        modelRuntimeRegistry.unregister(modelId);
        modelRouteService.clearPolicyCache();
        log.info("模型配置已删除 modelId={}（配额一并删除，调用日志保留）", modelId);
    }

    /**
     * 启动自愈：服务重启后按库中“启用”模型重新载入运行时配置（Key 解密仅驻留内存），
     * 避免重启后已启用模型被判为“未生效”；单个模型解密失败只记录错误，不阻断启动。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void loadEnabledModels() {
        for (ModelConfig model : modelConfigMapper.selectList(null)) {
            if (!STATUS_ENABLED.equals(model.getStatus())) {
                continue;
            }
            try {
                registerRuntime(model);
            } catch (RuntimeException ex) {
                log.error("启动载入模型配置失败，已跳过 modelId={}", model.getModelId(), ex);
            }
        }
    }

    /** 复核通过后应用模型配置：解密 Key 写入运行时；失败显式抛出，不伪造成功。 */
    public void apply(ApplyModelConfigCommand command) {
        if (command == null || command.modelId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "模型 ID 不能为空");
        }
        ModelConfig model = modelConfigMapper.selectById(command.modelId());
        if (model == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "模型配置不存在，无法应用：id=" + command.modelId());
        }
        registerRuntime(model);
    }

    private void registerRuntime(ModelConfig model) {
        String apiKey;
        try {
            if (model.getApiKeyCipher() == null || model.getApiKeyCipher().isBlank()) {
                throw new IllegalStateException("模型 Key 未配置");
            }
            apiKey = apiKeyCipher.decrypt(model.getApiKeyCipher());
        } catch (IllegalStateException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "模型 Key 密文解析失败，配置未生效");
        }
        modelRuntimeRegistry.register(
                new AppliedModelConfig(model.getModelId(), model.getBaseUrl(), apiKey,
                        model.getModelName(), model.getAccessType()));
    }

    private ModelConfig requireModel(long modelId) {
        ModelConfig model = modelConfigMapper.selectById(modelId);
        if (model == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "模型不存在：" + modelId);
        }
        return model;
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
        return value.trim();
    }

    private static String normalizeAccessType(String accessType) {
        String normalized = requireText(accessType, "接入方式").toUpperCase(Locale.ROOT);
        if (!ACCESS_API.equals(normalized) && !ACCESS_LOCAL.equals(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "接入方式仅支持 API 或 LOCAL：" + accessType);
        }
        return normalized;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static ModelVO toVO(ModelConfig model) {
        return new ModelVO(model.getModelId(), model.getModelName(), model.getProvider(),
                model.getAccessType(), model.getBaseUrl(), model.getStatus(),
                statusLabel(model.getStatus()), model.getRemark());
    }

    private static String statusLabel(String status) {
        return switch (status) {
            case STATUS_GREY -> "灰度验证";
            case STATUS_ENABLED -> "启用";
            case STATUS_DISABLED -> "停用";
            default -> status;
        };
    }
}
