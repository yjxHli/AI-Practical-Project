package com.xjy.curriculum.controller;

import com.xjy.curriculum.model.SuggestionCreatedVO;
import com.xjy.curriculum.model.TagSyncResultVO;
import com.xjy.curriculum.model.UpdatePromptVO;
import com.xjy.curriculum.service.CourseUpdateSuggestionService;
import com.xjy.curriculum.service.IndustryTagSyncService;
import com.xjy.curriculum.service.UpdatePromptService;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T197/T199/T318：标签同步、课程更新提示与转建议 API 契约测试（AC-53/AC-54）。
 * Implements: spec.md#REQ-53、REQ-54；plan.md#3.2 `/course-updates/**`（v3.42.0）。
 */
@DisplayName("课程更新 API（REQ-53/REQ-54）")
class CourseUpdateControllerTest {

    private IndustryTagSyncService syncService;
    private UpdatePromptService promptService;
    private CourseUpdateSuggestionService suggestionService;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        syncService = mock(IndustryTagSyncService.class);
        promptService = mock(UpdatePromptService.class);
        suggestionService = mock(CourseUpdateSuggestionService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CourseUpdateController(syncService, promptService,
                        suggestionService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    @DisplayName("AC-53 POST 同步产业技能标签返回写入与总数")
    void ac53_syncReturnsCounts() throws Exception {
        when(syncService.sync()).thenReturn(new TagSyncResultVO(3, 3));

        mockMvc.perform(post("/api/v1/course-updates/tag-sync"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.synced").value(3))
                .andExpect(jsonPath("$.data.total").value(3));
    }

    @Test
    @DisplayName("AC-54 GET 更新提示返回已持久化的增长率/覆盖状态/建议/待更新与高优先级标记")
    void ac54_promptsReturnHintFields() throws Exception {
        when(promptService.storedPrompts()).thenReturn(List.of(
                new UpdatePromptVO("Java", "Java", 100.0, "课程补强",
                        "课程已覆盖但岗位需求上升，建议补强课程内容", true, true)));

        mockMvc.perform(get("/api/v1/course-updates/prompts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].skillName").value("Java"))
                .andExpect(jsonPath("$.data[0].growthRate").value(100.0))
                .andExpect(jsonPath("$.data[0].courseCoverage").value("课程补强"))
                .andExpect(jsonPath("$.data[0].suggestionText").isNotEmpty())
                .andExpect(jsonPath("$.data[0].pendingUpdate").value(true))
                .andExpect(jsonPath("$.data[0].highPriority").value(true));
    }

    @Test
    @DisplayName("AC-54 POST 重建更新提示：显式触发全量重算")
    void ac54_rebuildPrompts() throws Exception {
        when(promptService.prompts()).thenReturn(List.of(
                new UpdatePromptVO("Java", "Java", 100.0, "课程补强",
                        "课程已覆盖但岗位需求上升，建议补强课程内容", true, true)));

        mockMvc.perform(post("/api/v1/course-updates/prompts/rebuild"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].skillName").value("Java"));
    }

    @Test
    @DisplayName("AC-23 标签候选集：按 kind 返回已同步标签")
    void ac23_listTagOptions() throws Exception {
        when(syncService.listOptions("INDUSTRY")).thenReturn(List.of(
                new com.xjy.curriculum.model.TagSyncOptionVO(11L, "Java", "Java", "技能")));

        mockMvc.perform(get("/api/v1/course-updates/tags").param("kind", "INDUSTRY"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(11))
                .andExpect(jsonPath("$.data[0].tagName").value("Java"));
    }

    @Test
    @DisplayName("AC-54 按更新提示生成专业调整建议并返回建议编号")
    void ac54_generateSuggestionFromPrompt() throws Exception {
        when(suggestionService.create("E2ECovered")).thenReturn(new SuggestionCreatedVO(
                88L, "ADJ-20261201-001", "课程内容", "高",
                "课程内容更新（E2ECovered）：课程已覆盖但岗位需求上升，建议补强课程内容", "待确认"));

        mockMvc.perform(post("/api/v1/course-updates/prompts/E2ECovered/to-suggestion"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(88))
                .andExpect(jsonPath("$.data.adjNo").value("ADJ-20261201-001"))
                .andExpect(jsonPath("$.data.type").value("课程内容"))
                .andExpect(jsonPath("$.data.priority").value("高"))
                .andExpect(jsonPath("$.data.status").value("待确认"));
    }
}
