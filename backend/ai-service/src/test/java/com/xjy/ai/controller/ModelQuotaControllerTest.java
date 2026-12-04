package com.xjy.ai.controller;

import com.xjy.ai.model.QuotaCommand;
import com.xjy.ai.model.QuotaVO;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 模型配额 API 契约测试（T114）。
 * Implements: plan.md#3.2 /api/v1/admin/models/{id}/quota；spec.md#REQ-69、AC-71。
 */
class ModelQuotaControllerTest {

    private static final String QUOTA_JSON = """
            {"monthlyTokenQuota":2000000,"alertThresholdPct":85,"notifyMethod":"EMAIL"}
            """;

    private final QuotaGuard quotaGuard = mock(QuotaGuard.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ModelQuotaController(quotaGuard))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("REQ-69 GET /api/v1/admin/models/{id}/quota：返回本周期配额与已用量")
    void req69_getQuota() throws Exception {
        when(quotaGuard.currentQuota(1L)).thenReturn(new QuotaVO(1L, "2026-11", 2_000_000L,
                850_000L, new BigDecimal("85"), "EMAIL"));

        mockMvc.perform(get("/api/v1/admin/models/1/quota"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.quotaMonth").value("2026-11"))
                .andExpect(jsonPath("$.data.monthlyTokenQuota").value(2000000))
                .andExpect(jsonPath("$.data.notifyMethod").value("EMAIL"));
    }

    @Test
    @DisplayName("REQ-69 PUT /api/v1/admin/models/{id}/quota：配额/阈值/通知方式保存成功")
    void req69_putQuota() throws Exception {
        when(quotaGuard.updateQuota(eq(1L), any(QuotaCommand.class)))
                .thenReturn(new QuotaVO(1L, "2026-11", 2_000_000L, 0L,
                        new BigDecimal("85"), "EMAIL"));

        mockMvc.perform(put("/api/v1/admin/models/1/quota")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(QUOTA_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.alertThresholdPct").value(85));
    }

    @Test
    @DisplayName("REQ-69 PUT /api/v1/admin/models/{id}/quota：非法配置显式 400")
    void req69_putInvalidQuota() throws Exception {
        when(quotaGuard.updateQuota(eq(1L), any(QuotaCommand.class)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "月度配额必须大于 0"));

        mockMvc.perform(put("/api/v1/admin/models/1/quota")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(QUOTA_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PARAM_INVALID"));
    }
}
