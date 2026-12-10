package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.data.mapper.AdjustmentWindowMapper;
import com.xjy.data.model.AdjustmentWindowEntity;
import com.xjy.data.model.AdjustmentWindowStartCommand;
import com.xjy.data.model.ReviewCommand;
import com.xjy.data.model.WindowVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T217：调整窗口与评审进度服务测试（AC-49）。
 * 起止时间/当前阶段/四级评审状态·时间·负责人·待确认数；当前阶段通过/驳回并持久化审批人/意见/时间。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@DisplayName("AdjustmentWindowService 调整窗口（AC-49）")
class AdjustmentWindowServiceTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Clock CLOCK = Clock.fixed(
            Instant.parse("2026-12-08T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private static final UserContext.CurrentUser REVIEWER = new UserContext.CurrentUser(
            1001L, List.of("专业负责人"), List.of("建议审阅确认"), "全校");

    private final AdjustmentWindowMapper mapper = mock(AdjustmentWindowMapper.class);
    private AdjustmentWindowService service;

    @BeforeEach
    void setUp() {
        service = new AdjustmentWindowService(mapper, MAPPER, CLOCK);
    }

    @Test
    @DisplayName("AC-49 窗口起止/当前阶段与四级评审进度完整展示")
    void ac49_windowAndReviewStages() {
        AdjustmentWindowEntity entity = windowEntity();
        when(mapper.findLatest()).thenReturn(entity);
        when(mapper.countPendingSuggestions()).thenReturn(3L);

        WindowVO window = service.window();

        assertThat(window.windowName()).isEqualTo("2026 年度专业调整窗口");
        assertThat(window.startDate()).isEqualTo("2026-03-01");
        assertThat(window.endDate()).isEqualTo("2026-06-30");
        assertThat(window.currentStage()).isEqualTo("课程委员会");
        assertThat(window.stages()).hasSize(4);
        assertThat(window.stages().get(0).stageOrder()).isEqualTo(1);
        assertThat(window.stages().get(0).reviewLevel()).isEqualTo("系初审");
        assertThat(window.stages().get(0).reviewStatus()).isEqualTo("已通过");
        assertThat(window.stages().get(1).pendingCount()).isEqualTo(3);
        assertThat(window.stages().get(1).owner()).isEqualTo("课程委员会");
        assertThat(window.stages().get(1).reviewStatus()).isEqualTo("进行中");
    }

    @Test
    @DisplayName("AC-49 当前阶段通过：审批人/意见/时间持久化并推进下一阶段")
    void ac49_approveCurrentStageAdvances() throws Exception {
        AdjustmentWindowEntity entity = windowEntity();
        when(mapper.findLatest()).thenReturn(entity);
        when(mapper.countPendingSuggestions()).thenReturn(1L);
        when(mapper.updateProgress(eq(1L), anyString(), anyString())).thenReturn(1);

        WindowVO window = service.review(
                new ReviewCommand(2, "APPROVE", "同意进入课程委员会"), REVIEWER);

        ArgumentCaptor<String> currentStage = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(mapper).updateProgress(eq(1L), currentStage.capture(), json.capture());
        assertThat(currentStage.getValue()).isEqualTo("院学术委员会");

        JsonNode stages = MAPPER.readTree(json.getValue());
        JsonNode reviewed = stages.get(1);
        assertThat(reviewed.get("reviewStatus").asText()).isEqualTo("已通过");
        assertThat(reviewed.get("reviewTime").asText()).isEqualTo("2026-12-08 10:00:00");
        assertThat(reviewed.get("reviewOpinion").asText()).isEqualTo("同意进入课程委员会");
        assertThat(reviewed.get("operator").asText()).isEqualTo("1001");
        assertThat(stages.get(2).get("reviewStatus").asText()).isEqualTo("进行中");

        assertThat(window.currentStage()).isEqualTo("院学术委员会");
        assertThat(window.stages().get(1).reviewStatus()).isEqualTo("已通过");
        assertThat(window.stages().get(1).reviewOpinion()).isEqualTo("同意进入课程委员会");
    }

    @Test
    @DisplayName("AC-49 驳回：未填写意见显式 400 且不落库")
    void ac49_rejectRequiresOpinion() {
        when(mapper.findLatest()).thenReturn(windowEntity());

        assertThatThrownBy(() -> service.review(new ReviewCommand(2, "REJECT", "  "), REVIEWER))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(mapper, never()).updateProgress(eq(1L), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-49 驳回：停留当前阶段并记录驳回意见")
    void ac49_rejectStaysOnCurrentStage() {
        when(mapper.findLatest()).thenReturn(windowEntity());
        when(mapper.countPendingSuggestions()).thenReturn(1L);
        when(mapper.updateProgress(eq(1L), anyString(), anyString())).thenReturn(1);

        WindowVO window = service.review(new ReviewCommand(2, "REJECT", "课程目标需补充"), REVIEWER);

        assertThat(window.currentStage()).isEqualTo("课程委员会");
        assertThat(window.stages().get(1).reviewStatus()).isEqualTo("已驳回");
        assertThat(window.stages().get(1).reviewOpinion()).isEqualTo("课程目标需补充");
    }

    @Test
    @DisplayName("AC-49 仅当前阶段可操作：跳阶段显式 409")
    void ac49_onlyCurrentStageOperable() {
        when(mapper.findLatest()).thenReturn(windowEntity());

        assertThatThrownBy(() -> service.review(new ReviewCommand(3, "APPROVE", null), REVIEWER))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("AC-49 缺少建议审阅确认权限：显式 403")
    void ac49_requiresReviewPermission() {
        UserContext.CurrentUser teacher = new UserContext.CurrentUser(
                2002L, List.of("教师"), List.of("资源下载"), "全校");

        assertThatThrownBy(() -> service.review(new ReviewCommand(1, "APPROVE", null), teacher))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("AC-49 评审进度缺失：空列表，不伪造阶段")
    void ac49_missingStagesYieldsEmpty() {
        AdjustmentWindowEntity entity = new AdjustmentWindowEntity();
        entity.setWindowName("空进度窗口");
        entity.setReviewStagesJson(null);
        when(mapper.findLatest()).thenReturn(entity);

        assertThat(service.window().stages()).isEmpty();
    }

    @Test
    @DisplayName("AC-49 未配置调整窗口：显式 404")
    void ac49_noWindowIs404() {
        when(mapper.findLatest()).thenReturn(null);

        assertThatThrownBy(() -> service.window())
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("AC-49 历史阶段缺少 pendingCount：评审通过不抛空指针")
    void ac49_missingPendingCountTolerated() {
        AdjustmentWindowEntity entity = new AdjustmentWindowEntity();
        entity.setId(9L);
        entity.setWindowName("历史窗口");
        entity.setReviewStagesJson("[{\"reviewLevel\":\"阶段A\",\"reviewStatus\":\"进行中\",\"owner\":\"测试\"},"
                + "{\"reviewLevel\":\"阶段B\",\"reviewStatus\":\"待评审\",\"owner\":\"测试\"}]");
        when(mapper.findLatest()).thenReturn(entity);
        when(mapper.countPendingSuggestions()).thenReturn(0L);
        when(mapper.updateProgress(eq(9L), anyString(), anyString())).thenReturn(1);

        WindowVO window = service.review(new ReviewCommand(1, "APPROVE", "通过"), REVIEWER);

        assertThat(window.currentStage()).isEqualTo("阶段B");
        assertThat(window.stages().get(0).reviewStatus()).isEqualTo("已通过");
    }

    @Test
    @DisplayName("AC-49 发起新评审主题：新建窗口并继承阶段模板、重置进度")
    void ac49_startNewReviewTheme() {
        when(mapper.findLatest()).thenReturn(windowEntity());
        when(mapper.insert(any())).thenReturn(1);
        when(mapper.countPendingSuggestions()).thenReturn(0L);

        WindowVO window = service.start(new AdjustmentWindowStartCommand(
                "课程内容更新（团队协作）：岗位需求上升且课程未覆盖，建议优先新增相关技能点",
                null, null), REVIEWER);

        assertThat(window.windowName()).contains("团队协作");
        assertThat(window.currentStage()).isEqualTo("系初审");
        assertThat(window.stages().get(0).reviewStatus()).isEqualTo("进行中");
        assertThat(window.stages().get(1).reviewStatus()).isEqualTo("待评审");
        verify(mapper).insert(any());
    }

    @Test
    @DisplayName("AC-49 重新发起评审：清空审批记录并把首阶段置为进行中")
    void ac49_restartResetsStages() {
        AdjustmentWindowEntity entity = windowEntity();
        when(mapper.findLatest()).thenReturn(entity);
        when(mapper.countPendingSuggestions()).thenReturn(0L);
        when(mapper.updateProgress(eq(1L), anyString(), anyString())).thenReturn(1);

        WindowVO window = service.restart(REVIEWER);

        assertThat(window.currentStage()).isEqualTo("系初审");
        assertThat(window.stages().get(0).reviewStatus()).isEqualTo("进行中");
        assertThat(window.stages().get(1).reviewStatus()).isEqualTo("待评审");
        assertThat(window.stages().get(0).reviewTime()).isNull();
        assertThat(window.stages().get(0).operator()).isNull();
        verify(mapper).updateProgress(eq(1L), eq("系初审"), anyString());
    }

    private static AdjustmentWindowEntity windowEntity() {
        AdjustmentWindowEntity entity = new AdjustmentWindowEntity();
        entity.setId(1L);
        entity.setWindowName("2026 年度专业调整窗口");
        entity.setStartDate(LocalDate.of(2026, 3, 1));
        entity.setEndDate(LocalDate.of(2026, 6, 30));
        entity.setCurrentStage("课程委员会");
        entity.setReviewStagesJson("[{\"reviewLevel\":\"系初审\",\"reviewStatus\":\"已完成\","
                + "\"reviewTime\":\"2026-03-10\",\"owner\":\"软件工程系\",\"pendingCount\":0},"
                + "{\"reviewLevel\":\"课程委员会\",\"reviewStatus\":\"进行中\","
                + "\"reviewTime\":null,\"owner\":\"课程委员会\",\"pendingCount\":3},"
                + "{\"reviewLevel\":\"院学术委员会\",\"reviewStatus\":\"未开始\","
                + "\"reviewTime\":null,\"owner\":\"院学术委员会\",\"pendingCount\":0},"
                + "{\"reviewLevel\":\"校长办公会\",\"reviewStatus\":\"未开始\","
                + "\"reviewTime\":null,\"owner\":\"校长办公会\",\"pendingCount\":0}]");
        return entity;
    }
}
