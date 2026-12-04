package com.xjy.ai.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

/**
 * AI 大模型配置实体（model_config）。
 * Implements: db-design.md#TABLE-08；spec.md#REQ-67、REQ-68。
 */
@TableName("model_config")
public class ModelConfig {

    @TableId(value = "id", type = IdType.AUTO)
    private Long modelId;
    private String modelName;
    private String provider;
    private String accessType;
    private String baseUrl;
    private String apiKeyCipher;
    private String status;
    private String routeRole;
    private String routeTriggerJson;
    private Integer routeEnabled;
    private String remark;

    public Long getModelId() {
        return modelId;
    }

    public void setModelId(Long modelId) {
        this.modelId = modelId;
    }

    public String getModelName() {
        return modelName;
    }

    public void setModelName(String modelName) {
        this.modelName = modelName;
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getAccessType() {
        return accessType;
    }

    public void setAccessType(String accessType) {
        this.accessType = accessType;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getApiKeyCipher() {
        return apiKeyCipher;
    }

    public void setApiKeyCipher(String apiKeyCipher) {
        this.apiKeyCipher = apiKeyCipher;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getRouteRole() {
        return routeRole;
    }

    public void setRouteRole(String routeRole) {
        this.routeRole = routeRole;
    }

    public String getRouteTriggerJson() {
        return routeTriggerJson;
    }

    public void setRouteTriggerJson(String routeTriggerJson) {
        this.routeTriggerJson = routeTriggerJson;
    }

    public Integer getRouteEnabled() {
        return routeEnabled;
    }

    public void setRouteEnabled(Integer routeEnabled) {
        this.routeEnabled = routeEnabled;
    }

    public String getRemark() {
        return remark;
    }

    public void setRemark(String remark) {
        this.remark = remark;
    }
}
