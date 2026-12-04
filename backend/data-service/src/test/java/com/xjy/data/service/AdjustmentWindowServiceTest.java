package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.AdjustmentWindowMapper;
import com.xjy.data.model.AdjustmentWindowEntity;
import com.xjy.data.model.WindowVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T217：调整窗口与评审进度服务测试（AC-49）。
 * 起止时间/当前阶段/四级评审状态·时间·负责人·待确认数；展示性；未配置显式 404。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@DisplayName("AdjustmentWindowService 调整窗口（AC-49）")
class AdjustmentWindowServiceTest {

    private final AdjustmentWindowMapper mapper = mock(AdjustmentWindowMapper.class);
    private AdjustmentWindowService service;

    @BeforeEach
    void setUp() {
        service = new AdjustmentWindowService(mapper, new ObjectMapper());
    }

    @Test
    @DisplayName("AC-49 窗口起止/当前阶段与四级评审进度完整展示")
    void ac49_windowAndReviewStages() {
        AdjustmentWindowEntity entity = new AdjustmentWindowEntity();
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
        when(mapper.findLatest()).thenReturn(entity);

        WindowVO window = service.window();

        assertThat(window.windowName()).isEqualTo("2026 年度专业调整窗口");
        assertThat(window.startDate()).isEqualTo("2026-03-01");
        assertThat(window.endDate()).isEqualTo("2026-06-30");
        assertThat(window.currentStage()).isEqualTo("课程委员会");
        assertThat(window.stages()).hasSize(4);
        assertThat(window.stages().get(0).reviewLevel()).isEqualTo("系初审");
        assertThat(window.stages().get(0).reviewStatus()).isEqualTo("已完成");
        assertThat(window.stages().get(1).pendingCount()).isEqualTo(3);
        assertThat(window.stages().get(1).owner()).isEqualTo("课程委员会");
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
}
