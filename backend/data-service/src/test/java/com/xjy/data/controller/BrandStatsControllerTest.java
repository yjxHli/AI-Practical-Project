package com.xjy.data.controller;

import com.xjy.data.model.BrandStatsVO;
import com.xjy.data.service.BrandStatsService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 登录页品牌统计接口契约测试（T041）。
 * Implements: spec.md#REQ-28、AC-33；plan.md#3.2 /api/v1/brand/stats。
 */
class BrandStatsControllerTest {

    private final BrandStatsService brandStatsService = mock(BrandStatsService.class);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new BrandStatsController(brandStatsService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    @DisplayName("AC-33 登录页品牌统计：返回岗位需求/技能标签/企业/城市/招聘记录五项数值")
    void ac33_brandStats_returnsAllMetrics() throws Exception {
        when(brandStatsService.stats())
                .thenReturn(new BrandStatsVO(1246800L, 356L, 28416L, 27L, 1246800L));

        mockMvc.perform(get("/api/v1/brand/stats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("0"))
                .andExpect(jsonPath("$.data.jobDemand").value(1246800))
                .andExpect(jsonPath("$.data.skillTags").value(356))
                .andExpect(jsonPath("$.data.enterprises").value(28416))
                .andExpect(jsonPath("$.data.cities").value(27))
                .andExpect(jsonPath("$.data.records").value(1246800));
    }
}
