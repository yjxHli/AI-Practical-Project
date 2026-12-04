package com.xjy.data.service;

import com.xjy.data.controller.AchievementController;
import com.xjy.data.mapper.AchievementLedgerMapper;
import com.xjy.data.model.AchievementRow;
import com.xjy.data.model.AchievementVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T252：年度建设成果台账测试（AC-64）。
 * 五类成果的成果名称、本年完成、累计成果、责任单位、完成进度、状态自动汇总。
 * Implements: spec.md#REQ-62、AC-64；plan.md#3.2 `/api/v1/achievements`。
 */
@DisplayName("AchievementService 年度建设成果台账（AC-64）")
class AchievementServiceTest {

    private AchievementLedgerMapper ledgerMapper;
    private AchievementService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        ledgerMapper = mock(AchievementLedgerMapper.class);
        service = new AchievementService(ledgerMapper);
        mockMvc = MockMvcBuilders.standaloneSetup(new AchievementController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @ParameterizedTest(name = "成果类别 {0} → {1}")
    @CsvSource({
            "PROFESSION, 专业方向",
            "COURSE_CONTENT, 课程内容",
            "SKILL_POINT, 知识技能点",
            "PRACTICE_PROJECT, 实践项目",
            "TEACHING_RESOURCE, 教学资源"
    })
    @DisplayName("AC-64 五类成果类别映射为中文展示名")
    void ac64_categoryLabel(String category, String label) {
        when(ledgerMapper.listAchievements(2026)).thenReturn(List.of(
                new AchievementRow(category, "成果A", 1, 2, "教务处",
                        new BigDecimal("50.00"), "进行中")));

        List<AchievementVO> rows = service.achievements(2026);

        assertThat(rows).hasSize(1);
        assertThat(rows.get(0).category()).isEqualTo(category);
        assertThat(rows.get(0).categoryLabel()).isEqualTo(label);
    }

    @Test
    @DisplayName("AC-64 成果台账：五类固定顺序，本年/累计/责任单位/进度/状态与实际一致")
    void ac64_fullLedger() {
        when(ledgerMapper.listAchievements(2026)).thenReturn(List.of(
                new AchievementRow("PROFESSION", "软件技术专业方向", 2, 6, "软件学院",
                        new BigDecimal("85.00"), "已完成"),
                new AchievementRow("COURSE_CONTENT", "课程内容更新", 6, 10, "教务处",
                        new BigDecimal("60.00"), "进行中"),
                new AchievementRow("SKILL_POINT", "知识技能点建设", 12, 30, "软件学院",
                        new BigDecimal("40.00"), "进行中"),
                new AchievementRow("PRACTICE_PROJECT", "实践项目", 2, 5, "实训中心",
                        new BigDecimal("80.00"), "已完成"),
                new AchievementRow("TEACHING_RESOURCE", "教学资源库", 4, 8, "教务处",
                        new BigDecimal("50.00"), "进行中")));

        List<AchievementVO> rows = service.achievements(2026);

        assertThat(rows).extracting(AchievementVO::category)
                .containsExactly("PROFESSION", "COURSE_CONTENT", "SKILL_POINT",
                        "PRACTICE_PROJECT", "TEACHING_RESOURCE");
        assertThat(rows).extracting(AchievementVO::categoryLabel)
                .containsExactly("专业方向", "课程内容", "知识技能点", "实践项目", "教学资源");
        AchievementVO course = rows.get(1);
        assertThat(course.achievementName()).isEqualTo("课程内容更新");
        assertThat(course.yearlyCompleted()).isEqualTo(6);
        assertThat(course.cumulative()).isEqualTo(10);
        assertThat(course.responsibleOrg()).isEqualTo("教务处");
        assertThat(course.progressPct()).isEqualByComparingTo("60.0");
        assertThat(course.achStatus()).isEqualTo("进行中");
    }

    @Test
    @DisplayName("AC-64 年度缺省当前年、无台账数据返回空列表、非法年度显式 400")
    void ac64_yearHandling() {
        when(ledgerMapper.listAchievements(LocalDate.now().getYear())).thenReturn(List.of());

        assertThat(service.achievements(null)).isEmpty();

        assertThatThrownBy(() -> service.achievements(1999))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(ledgerMapper, never()).listAchievements(1999);
    }

    @Test
    @DisplayName("AC-64 GET /api/v1/achievements?year= 返回成果台账")
    void ac64_endpoint() throws Exception {
        when(ledgerMapper.listAchievements(2026)).thenReturn(List.of(
                new AchievementRow("COURSE_CONTENT", "课程内容更新", 6, 10, "教务处",
                        new BigDecimal("60.00"), "进行中")));

        mockMvc.perform(get("/api/v1/achievements").param("year", "2026"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].category").value("COURSE_CONTENT"))
                .andExpect(jsonPath("$.data[0].categoryLabel").value("课程内容"))
                .andExpect(jsonPath("$.data[0].achievementName").value("课程内容更新"))
                .andExpect(jsonPath("$.data[0].yearlyCompleted").value(6))
                .andExpect(jsonPath("$.data[0].cumulative").value(10))
                .andExpect(jsonPath("$.data[0].progressPct").value(60.0))
                .andExpect(jsonPath("$.data[0].achStatus").value("进行中"));
    }
}
