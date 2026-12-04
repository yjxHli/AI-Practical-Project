package com.xjy.curriculum.controller;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xjy.curriculum.model.CourseImpactFactsVO;
import com.xjy.curriculum.model.CourseSkillPointSnapshotVO;
import com.xjy.curriculum.model.SkillSnapshotVO;
import com.xjy.curriculum.model.UpdatePromptVO;
import com.xjy.curriculum.service.CourseImpactService;
import com.xjy.curriculum.service.CourseSkillSnapshotService;
import com.xjy.curriculum.service.UpdatePromptService;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * T161 课程技能快照内部接口契约（生产端）：返回原始 VO，字段 standardTagIds 与 data-service 消费端一致。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/internal/course/skill-snapshot`。
 */
@DisplayName("课程技能快照内部接口契约（REQ-15/AC-19）")
class InternalCourseControllerTest {

  private CourseSkillSnapshotService courseSkillSnapshotService;
  private CourseImpactService courseImpactService;
  private UpdatePromptService updatePromptService;
  private MockMvc mockMvc;

  @BeforeEach
  void setUp() {
    courseSkillSnapshotService = mock(CourseSkillSnapshotService.class);
    courseImpactService = mock(CourseImpactService.class);
    updatePromptService = mock(UpdatePromptService.class);
    mockMvc = MockMvcBuilders
        .standaloneSetup(new InternalCourseController(courseSkillSnapshotService,
            courseImpactService, updatePromptService))
        .build();
  }

  @Test
  @DisplayName("AC-19 契约：GET /internal/course/skill-snapshot 返回 standardTagIds（非 Result 包装）")
  void skillSnapshotReturnsStandardTagIds() throws Exception {
    when(courseSkillSnapshotService.skillSnapshot())
        .thenReturn(new SkillSnapshotVO(List.of(2L, 3L, 4L, 5L)));

    mockMvc.perform(get("/internal/course/skill-snapshot"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.standardTagIds.length()").value(4))
        .andExpect(jsonPath("$.standardTagIds[0]").value(2))
        .andExpect(jsonPath("$.standardTagIds[3]").value(5))
        .andExpect(jsonPath("$.code").doesNotExist());
  }

  @Test
  @DisplayName("REQ-18 契约：GET /internal/course/skill-points 返回技能点与关联标签（非 Result 包装）")
  void skillPointsReturnsCoursePointsWithTags() throws Exception {
    when(courseSkillSnapshotService.skillPoints()).thenReturn(List.of(
        new CourseSkillPointSnapshotVO(11L, 1L, "软件工程", "后端开发", "Java 后端开发",
            List.of("Java", "Spring Boot"))));

    mockMvc.perform(get("/internal/course/skill-points"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].pointName").value("Java 后端开发"))
        .andExpect(jsonPath("$[0].courseName").value("软件工程"))
        .andExpect(jsonPath("$[0].tags.length()").value(2))
        .andExpect(jsonPath("$[0].code").doesNotExist());
  }

  @Test
  @DisplayName("AC-50 契约：GET /internal/course/impact-facts 返回课程/对齐/资源事实")
  void impactFactsContract() throws Exception {
    when(courseImpactService.impactFacts()).thenReturn(new CourseImpactFactsVO(1L,
        "2026-2027", "E2E-V1", 10L, 6L, 3L, 2L));

    mockMvc.perform(get("/internal/course/impact-facts"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.courseSystemId").value(1))
        .andExpect(jsonPath("$.courseTotal").value(10))
        .andExpect(jsonPath("$.coursesWithSkillPoint").value(6))
        .andExpect(jsonPath("$.attachmentTotal").value(3))
        .andExpect(jsonPath("$.coursesWithAttachment").value(2))
        .andExpect(jsonPath("$.code").doesNotExist());
  }

  @Test
  @DisplayName("AC-43 契约：GET /internal/course/update-prompts 返回 update_hint 只读快照（非 Result 包装）")
  void updatePromptsContract() throws Exception {
    when(updatePromptService.storedPrompts()).thenReturn(List.of(
        new UpdatePromptVO("Java", "Java", 25.0, "课程补强",
            "课程已覆盖但岗位需求上升，建议补强课程内容", true, true)));

    mockMvc.perform(get("/internal/course/update-prompts"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.length()").value(1))
        .andExpect(jsonPath("$[0].skillName").value("Java"))
        .andExpect(jsonPath("$[0].courseCoverage").value("课程补强"))
        .andExpect(jsonPath("$[0].suggestionText")
            .value("课程已覆盖但岗位需求上升，建议补强课程内容"))
        .andExpect(jsonPath("$[0].code").doesNotExist());
  }
}
