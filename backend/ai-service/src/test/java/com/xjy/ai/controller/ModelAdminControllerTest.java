package com.xjy.ai.controller;

import com.xjy.ai.model.ApplyModelConfigCommand;
import com.xjy.ai.model.ModelCommand;
import com.xjy.ai.model.ModelVO;
import com.xjy.ai.service.ModelAdminService;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模型接入管理 API 契约测试（T109）。
 * Implements: plan.md#3.2 /api/v1/admin/models 系列与 /internal/ai/model-config/apply；
 * spec.md#REQ-67、AC-69、REQ-74、AC-92。
 */
class ModelAdminControllerTest {

    private static final String MODEL_JSON = """
            {"modelName":"GPT-4o","provider":"OpenAI","accessType":"API",
             "baseUrl":"https://api.openai.com/v1","apiKey":"sk-live-abc123","remark":"主力模型"}
            """;

    private final ModelAdminService modelAdminService = mock(ModelAdminService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ModelAdminController(modelAdminService),
                    new InternalModelConfigController(modelAdminService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @BeforeEach
    void stubCreate() {
        when(modelAdminService.create(any(ModelCommand.class)))
                .thenReturn(new ModelVO(1L, "GPT-4o", "OpenAI", "API",
                        "https://api.openai.com/v1", "GREY", "灰度验证", "主力模型"));
    }

    @Test
    @DisplayName("AC-69 POST /api/v1/admin/models：保存后进入灰度验证，响应不含 API Key")
    void ac69_createReturnsModelWithoutApiKey() throws Exception {
        mockMvc.perform(post("/api/v1/admin/models")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MODEL_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.modelId").value(1))
                .andExpect(jsonPath("$.data.status").value("GREY"))
                .andExpect(jsonPath("$.data.statusLabel").value("灰度验证"))
                .andExpect(jsonPath("$.data.apiKey").doesNotExist())
                .andExpect(jsonPath("$.data.apiKeyCipher").doesNotExist());
    }

    @Test
    @DisplayName("REQ-67 GET /api/v1/admin/models：返回模型列表（Key 不回显）")
    void req67_listReturnsModels() throws Exception {
        when(modelAdminService.list()).thenReturn(List.of(
                new ModelVO(1L, "GPT-4o", "OpenAI", "API",
                        "https://api.openai.com/v1", "ENABLED", "启用", null)));

        mockMvc.perform(get("/api/v1/admin/models"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].modelName").value("GPT-4o"))
                .andExpect(jsonPath("$.data[0].apiKey").doesNotExist());
    }

    @Test
    @DisplayName("REQ-67 PUT /api/v1/admin/models/{id}：修改模型（Key 留空不改）")
    void req67_updateModel() throws Exception {
        when(modelAdminService.update(eq(1L), any(ModelCommand.class)))
                .thenReturn(new ModelVO(1L, "GPT-4o", "OpenAI", "API",
                        "https://api.openai.com/v1", "GREY", "灰度验证", "更新备注"));

        mockMvc.perform(put("/api/v1/admin/models/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(MODEL_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.remark").value("更新备注"));
        verify(modelAdminService).update(eq(1L), any(ModelCommand.class));
    }

    @Test
    @DisplayName("REQ-67 PUT /api/v1/admin/models/{id}/status：非法启停动作显式 400")
    void req67_changeStatusInvalidAction() throws Exception {
        doThrow(new ApiException(ErrorCode.PARAM_INVALID, "不支持的模型状态操作：RESTART"))
                .when(modelAdminService).changeStatus(1L, "RESTART");

        mockMvc.perform(put("/api/v1/admin/models/1/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"action\":\"RESTART\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }

    @Test
    @DisplayName("REQ-67 DELETE /api/v1/admin/models/{id}：删除模型及配额配置")
    void req67_deleteModel() throws Exception {
        mockMvc.perform(delete("/api/v1/admin/models/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        verify(modelAdminService).delete(1L);
    }

    @Test
    @DisplayName("REQ-67 删除不存在的模型：显式 404")
    void req67_deleteMissingModel_notFound() throws Exception {
        doThrow(new ApiException(ErrorCode.NOT_FOUND, "模型不存在：99"))
                .when(modelAdminService).delete(99L);

        mockMvc.perform(delete("/api/v1/admin/models/99"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("NOT_FOUND"));
    }

    @Test
    @DisplayName("AC-92 POST /internal/ai/model-config/apply：复核通过后应用配置返回成功")
    void ac92_internalApplySuccess() throws Exception {
        mockMvc.perform(post("/internal/ai/model-config/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelId\":1,\"config\":{\"source\":\"approval\"}}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"));
        verify(modelAdminService).apply(any(ApplyModelConfigCommand.class));
    }

    @Test
    @DisplayName("AC-92 应用配置失败：显式 503，不返回成功蒙混")
    void ac92_internalApplyFailure_explicit503() throws Exception {
        doThrow(new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "模型配置不存在，无法应用：id=99"))
                .when(modelAdminService).apply(any(ApplyModelConfigCommand.class));

        mockMvc.perform(post("/internal/ai/model-config/apply")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"modelId\":99,\"config\":{}}"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("SERVICE_UNAVAILABLE"));
    }
}
