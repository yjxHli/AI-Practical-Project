package com.xjy.data.controller;

import com.xjy.data.model.IndustryTagHeatVO;
import com.xjy.data.model.IndustryTagVO;
import com.xjy.data.model.StdTagVO;
import com.xjy.data.model.TagSyncSourceVO;
import com.xjy.data.service.IndustryTagHeatService;
import com.xjy.data.service.InternalTagService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T196/T198：内部标签同步源与产业标签热度契约测试（REQ-53/REQ-54）。
 * Implements: spec.md#REQ-53、REQ-54；plan.md#3.2 `/internal/data/tags`、`/industry-tag-heat`。
 */
@DisplayName("内部标签同步源与热度 API（REQ-53/REQ-54）")
class InternalTagControllerTest {

    private InternalTagService service;
    private IndustryTagHeatService heatService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(InternalTagService.class);
        heatService = mock(IndustryTagHeatService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new InternalTagController(service, heatService)).build();
    }

    @Test
    @DisplayName("REQ-53 GET /internal/data/tags 返回产业标签与标准标签清单")
    void req53_returnsIndustryAndStdTags() throws Exception {
        when(service.syncSource()).thenReturn(new TagSyncSourceVO(
                List.of(new IndustryTagVO("Java", "Java", "技能")),
                List.of(new StdTagVO(10L, "T01", "Java", "技能"))));

        mockMvc.perform(get("/internal/data/tags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.industryTags.length()").value(1))
                .andExpect(jsonPath("$.industryTags[0].sourceTagRef").value("Java"))
                .andExpect(jsonPath("$.industryTags[0].tagType").value("技能"))
                .andExpect(jsonPath("$.stdTags[0].id").value(10))
                .andExpect(jsonPath("$.stdTags[0].tagCode").value("T01"));
    }

    @Test
    @DisplayName("REQ-54 GET /internal/data/industry-tag-heat 返回增长率，上期为 0 时为 null")
    void req54_returnsGrowthRateWithNullWhenNotComputable() throws Exception {
        when(heatService.heat()).thenReturn(List.of(
                new IndustryTagHeatVO("Java", "Java", "技能", 10L, 5L, 100.0),
                new IndustryTagHeatVO("Rust", "Rust", "技能", 5L, 0L, null)));

        mockMvc.perform(get("/internal/data/industry-tag-heat"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].sourceTagRef").value("Java"))
                .andExpect(jsonPath("$[0].currentFreq").value(10))
                .andExpect(jsonPath("$[0].previousFreq").value(5))
                .andExpect(jsonPath("$[0].growthRate").value(100.0))
                .andExpect(jsonPath("$[1].growthRate").doesNotExist());
    }
}
