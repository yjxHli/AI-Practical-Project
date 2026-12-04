package com.xjy.user.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.user.client.NacosConfigClient;
import com.xjy.user.model.ParamVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 参数配置：读取 Nacos 当前值、生成复核快照、复核通过后经 Nacos OpenAPI 发布；
 * 不建 sys_param、不做双写；配置内容损坏或发布失败显式抛错（INV-07）。
 * Implements: spec.md#REQ-63、REQ-74、AC-75、AC-92；plan.md#1.4 AD-17、#3.2 /admin/params。
 */
@Service
public class ParamConfigService {

    private static final Logger log = LoggerFactory.getLogger(ParamConfigService.class);
    private static final Map<String, ParamDefinition> CATALOG = catalog();

    private final NacosConfigClient nacosConfigClient;
    private final ObjectMapper objectMapper;

    public ParamConfigService(NacosConfigClient nacosConfigClient, ObjectMapper objectMapper) {
        this.nacosConfigClient = nacosConfigClient;
        this.objectMapper = objectMapper;
    }

    /** 参数列表：逐项读取 Nacos 当前值，缺失项回退默认值。 */
    public List<ParamVO> list() {
        Map<String, String> current = readParams();
        return CATALOG.entrySet().stream()
                .map(entry -> new ParamVO(entry.getKey(),
                        current.getOrDefault(entry.getKey(), entry.getValue().defaultValue()),
                        entry.getValue().description()))
                .toList();
    }

    /** 生成参数变更复核快照；不直接写 Nacos（待复核通过后由 publish 生效）。 */
    public Map<String, Object> updatePayload(String key, String value, String description) {
        String normalizedKey = requireKey(key);
        String normalizedValue = requireValue(value);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("key", normalizedKey);
        payload.put("value", normalizedValue);
        if (description != null && !description.isBlank()) {
            payload.put("description", description.trim());
        }
        return payload;
    }

    /**
     * 复核通过后发布：合并当前配置后整体写回 Nacos；发布失败显式抛错（复核编排告警、复核单不回退）。
     */
    public void publish(Map<String, Object> payload) {
        String key = requireKey(text(payload, "key"));
        String value = requireValue(text(payload, "value"));
        Map<String, String> merged = new LinkedHashMap<>(readParams());
        merged.put(key, value);
        String content;
        try {
            content = objectMapper.writeValueAsString(merged);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("参数配置序列化失败：" + key, ex);
        }
        try {
            nacosConfigClient.publishContent(content);
        } catch (RuntimeException ex) {
            throw new IllegalStateException("参数发布失败：" + key, ex);
        }
        log.info("参数配置已发布 key={}, value={}", key, value);
    }

    private Map<String, String> readParams() {
        String content = nacosConfigClient.fetchContent();
        if (content == null || content.isBlank()) {
            return Collections.emptyMap();
        }
        try {
            Map<String, String> parsed = objectMapper.readValue(content,
                    new TypeReference<Map<String, String>>() {
                    });
            return parsed == null ? Collections.emptyMap() : parsed;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Nacos 参数配置解析失败：" + ex.getOriginalMessage(), ex);
        }
    }

    private static String requireKey(String key) {
        if (key == null || key.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "参数键不能为空");
        }
        String normalized = key.trim();
        if (!CATALOG.containsKey(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "未知参数键：" + normalized);
        }
        return normalized;
    }

    private static String requireValue(String value) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "参数值不能为空");
        }
        String normalized = value.trim();
        try {
            Double.parseDouble(normalized);
        } catch (NumberFormatException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "参数值必须为数值：" + normalized);
        }
        return normalized;
    }

    private static String text(Map<String, Object> payload, String key) {
        if (payload == null) {
            return null;
        }
        Object value = payload.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static Map<String, ParamDefinition> catalog() {
        Map<String, ParamDefinition> catalog = new LinkedHashMap<>();
        catalog.put("skill.heat.frequencyWeight",
                new ParamDefinition("技能热度-需求频次权重", "0.4"));
        catalog.put("skill.heat.salaryWeight",
                new ParamDefinition("技能热度-薪资溢价权重", "0.3"));
        catalog.put("skill.heat.growthWeight",
                new ParamDefinition("技能热度-需求增速权重", "0.3"));
        catalog.put("import.match.timeoutMinutes",
                new ParamDefinition("导入映射匹配超时（分钟）", "30"));
        return Collections.unmodifiableMap(catalog);
    }

    private record ParamDefinition(String description, String defaultValue) {
    }
}
