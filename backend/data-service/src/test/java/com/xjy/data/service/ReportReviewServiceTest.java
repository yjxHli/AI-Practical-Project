package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.data.controller.ReportReviewController;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReportReviewCmd;
import com.xjy.data.model.ReviewOpinionCmd;
import com.xjy.data.model.ReviewOpinionVO;
import com.xjy.data.model.ReviewProgressVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import com.xjy.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T250：评审与发布进度测试（AC-63）。
 * 四级流程状态/时间/评审人、专家人数与意见截止、评审人查看情况；外部专家只读+意见录入，无其他修改入口。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-progress|review-opinions`。
 */
@DisplayName("ReportReviewService 评审与发布进度（AC-63）")
class ReportReviewServiceTest {

    private static final String PROGRESS_JSON = "{\"stages\":["
            + "{\"reportReviewStage\":\"院内汇总与初审\",\"reviewStatus\":\"已完成\","
            + "\"reviewTime\":\"2026-11-20 10:00:00\",\"reviewer\":\"张三\"},"
            + "{\"reportReviewStage\":\"校领导审阅\",\"reviewStatus\":\"进行中\","
            + "\"reviewTime\":null,\"reviewer\":\"李四\"},"
            + "{\"reportReviewStage\":\"外部专家评审\",\"reviewStatus\":\"未开始\","
            + "\"reviewTime\":null,\"reviewer\":null},"
            + "{\"reportReviewStage\":\"成果发布与归档\",\"reviewStatus\":\"未开始\","
            + "\"reviewTime\":null,\"reviewer\":null}],"
            + "\"expertCount\":3,\"opinionDeadline\":\"2026-12-05\",\"viewed\":true}";

    private static final UserContext.CurrentUser REVIEWER = new UserContext.CurrentUser(
            4001L, List.of("专业负责人"), List.of("报告审阅"), "全校");

    private ReportMapper reportMapper;
    private AdjustmentWindowService adjustmentWindowService;
    private ReportReviewService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        reportMapper = mock(ReportMapper.class);
        adjustmentWindowService = mock(AdjustmentWindowService.class);
        service = new ReportReviewService(reportMapper, new ObjectMapper(),
                adjustmentWindowService);
        mockMvc = MockMvcBuilders.standaloneSetup(new ReportReviewController(service))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private static ReportEntity entity(long id) {
        ReportEntity entity = new ReportEntity();
        entity.setId(id);
        entity.setReportStatus("REVIEWING");
        entity.setReviewProgressJson(PROGRESS_JSON);
        entity.setReviewOpinionsJson(
                "[{\"expertName\":\"张教授\",\"opinionText\":\"结论清晰\","
                        + "\"recordedAt\":\"2026-11-30 10:00:00\"}]");
        return entity;
    }

    @Test
    @DisplayName("AC-63 评审进度：四级流程状态/时间/评审人、专家人数与意见截止、查看情况可见")
    void ac63_reviewProgress() {
        when(reportMapper.findById(1L)).thenReturn(entity(1L));

        ReviewProgressVO progress = service.progress(1L);

        assertThat(progress.expertCount()).isEqualTo(3);
        assertThat(progress.opinionDeadline()).isEqualTo("2026-12-05");
        assertThat(progress.viewed()).isTrue();
        assertThat(progress.stages()).extracting(ReviewProgressVO.ReviewStage::reportReviewStage)
                .containsExactly("院内汇总与初审", "校领导审阅", "外部专家评审", "成果发布与归档");
        assertThat(progress.stages().get(0).reviewStatus()).isEqualTo("已完成");
        assertThat(progress.stages().get(0).reviewTime()).isEqualTo("2026-11-20 10:00:00");
        assertThat(progress.stages().get(0).reviewer()).isEqualTo("张三");
        assertThat(progress.stages().get(2).reviewStatus()).isEqualTo("未开始");
    }

    @Test
    @DisplayName("AC-63 进度未配置：阶段为空列表、专家人数/截止为 null（展示性信息，不伪造）")
    void ac63_progressMissing() {
        ReportEntity entity = entity(2L);
        entity.setReviewProgressJson(null);
        when(reportMapper.findById(2L)).thenReturn(entity);

        ReviewProgressVO progress = service.progress(2L);

        assertThat(progress.stages()).isEmpty();
        assertThat(progress.expertCount()).isNull();
        assertThat(progress.opinionDeadline()).isNull();
        assertThat(progress.viewed()).isFalse();
    }

    @Test
    @DisplayName("AC-63 进度数据损坏：显式失败，不静默降级")
    void ac63_progressCorrupt() {
        ReportEntity entity = entity(3L);
        entity.setReviewProgressJson("{broken");
        when(reportMapper.findById(3L)).thenReturn(entity);

        assertThatThrownBy(() -> service.progress(3L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("评审进度");
    }

    @Test
    @DisplayName("AC-63 专家意见列表：按录入顺序返回专家/意见/记录时间")
    void ac63_listOpinions() {
        when(reportMapper.findById(1L)).thenReturn(entity(1L));

        List<ReviewOpinionVO> opinions = service.opinions(1L);

        assertThat(opinions).hasSize(1);
        assertThat(opinions.get(0).expertName()).isEqualTo("张教授");
        assertThat(opinions.get(0).opinionText()).isEqualTo("结论清晰");
        assertThat(opinions.get(0).recordedAt()).isEqualTo("2026-11-30 10:00:00");
    }

    @Test
    @DisplayName("AC-63 外部专家录入意见：追加保存到 review_opinions_json，无其他修改入口")
    void ac63_addOpinionAppends() throws Exception {
        ReportEntity entity = entity(1L);
        when(reportMapper.findById(1L)).thenReturn(entity);
        when(reportMapper.updateReviewData(eq(1L), anyString(), anyString())).thenReturn(1);

        ReviewOpinionVO created = service.addOpinion(1L, new ReviewOpinionCmd("王教授", "建议补充数据来源"));

        assertThat(created.expertName()).isEqualTo("王教授");
        assertThat(created.opinionText()).isEqualTo("建议补充数据来源");
        assertThat(created.recordedAt()).isNotBlank();

        ArgumentCaptor<String> progressCaptor = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> opinionsCaptor = ArgumentCaptor.forClass(String.class);
        verify(reportMapper).updateReviewData(eq(1L), progressCaptor.capture(),
                opinionsCaptor.capture());
        ReviewProgressVO updated = new ObjectMapper().readValue(progressCaptor.getValue(),
                ReviewProgressVO.class);
        assertThat(updated.expertCount()).isEqualTo(2);
        assertThat(updated.viewed()).isTrue();
        List<ReviewOpinionVO> saved = new ObjectMapper().readValue(opinionsCaptor.getValue(),
                new com.fasterxml.jackson.core.type.TypeReference<List<ReviewOpinionVO>>() {
                });
        assertThat(saved).hasSize(2);
        assertThat(saved.get(1).expertName()).isEqualTo("王教授");
        verify(reportMapper, never()).updateStatus(anyLong(), anyString());
    }

    @Test
    @DisplayName("AC-63 校领导审阅通过：阶段推进并记录评审人/意见/时间")
    void ac63_approveAdvancesStage() throws Exception {
        ReportEntity entity = entity(1L);
        entity.setReviewProgressJson(progressJson("已完成", "进行中", "未开始", "未开始"));
        when(reportMapper.findById(1L)).thenReturn(entity);
        when(reportMapper.updateReviewData(eq(1L), anyString(), anyString())).thenReturn(1);
        when(reportMapper.updateStatus(eq(1L), anyString())).thenReturn(1);

        ReviewProgressVO updated = service.review(1L,
                new ReportReviewCmd("APPROVE", "同意进入专家评审"), REVIEWER);

        assertThat(updated.stages().get(1).reviewStatus()).isEqualTo("已通过");
        assertThat(updated.stages().get(1).opinion()).isEqualTo("同意进入专家评审");
        assertThat(updated.stages().get(1).reviewer()).isEqualTo("用户 4001");
        assertThat(updated.stages().get(1).reviewTime()).isNotBlank();
        assertThat(updated.stages().get(2).reviewStatus()).isEqualTo("进行中");
        verify(reportMapper).updateStatus(1L, "REVIEWING");
    }

    @Test
    @DisplayName("AC-63 驳回：未填写意见显式 400 且不更新")
    void ac63_rejectRequiresOpinion() {
        ReportEntity entity = entity(1L);
        when(reportMapper.findById(1L)).thenReturn(entity);

        assertThatThrownBy(() -> service.review(1L,
                new ReportReviewCmd("REJECT", "  "), REVIEWER))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(reportMapper, never()).updateReviewData(anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-63 外部专家评审无意见：不得通过，显式 409")
    void ac63_expertStageRequiresOpinion() throws Exception {
        ReportEntity entity = entity(1L);
        entity.setReviewProgressJson(progressJson("已完成", "已完成", "进行中", "未开始"));
        entity.setReviewOpinionsJson(null);
        when(reportMapper.findById(1L)).thenReturn(entity);

        assertThatThrownBy(() -> service.review(1L,
                new ReportReviewCmd("APPROVE", null), REVIEWER))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.CONFLICT);
        verify(reportMapper, never()).updateReviewData(anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-63 最终阶段通过：报告状态置为已发布")
    void ac63_finalStagePublishes() throws Exception {
        ReportEntity entity = entity(1L);
        entity.setReviewProgressJson(progressJson("已完成", "已完成", "已完成", "进行中"));
        when(reportMapper.findById(1L)).thenReturn(entity);
        when(reportMapper.updateReviewData(eq(1L), anyString(), anyString())).thenReturn(1);
        when(reportMapper.updateStatus(eq(1L), anyString())).thenReturn(1);

        ReviewProgressVO updated = service.review(1L,
                new ReportReviewCmd("APPROVE", null), REVIEWER);

        assertThat(updated.stages().get(3).reviewStatus()).isEqualTo("已通过");
        verify(reportMapper).updateStatus(1L, "PUBLISHED");
    }

    @Test
    @DisplayName("AC-63 发起评审：历史报告补写四级评审进度并置为评审中")
    void ac63_initiateInitializesProgress() {
        ReportEntity entity = entity(5L);
        entity.setReviewProgressJson(null);
        when(reportMapper.findById(5L)).thenReturn(entity);
        when(adjustmentWindowService.window()).thenThrow(
                new ApiException(ErrorCode.NOT_FOUND, "尚未配置调整窗口"));
        when(reportMapper.updateReviewData(eq(5L), anyString(), anyString())).thenReturn(1);
        when(reportMapper.updateStatus(eq(5L), anyString())).thenReturn(1);

        ReviewProgressVO progress = service.initiate(5L, REVIEWER);

        assertThat(progress.stages()).hasSize(4);
        assertThat(progress.stages().get(0).reportReviewStage()).isEqualTo("院内初审");
        assertThat(progress.stages().get(0).reviewStatus()).isEqualTo("进行中");
        assertThat(progress.stages().get(1).reviewStatus()).isEqualTo("待评审");
        verify(reportMapper).updateStatus(5L, "REVIEWING");
    }

    @Test
    @DisplayName("AC-63 发起评审：无报告编制/审阅权限显式 403")
    void ac63_initiateRequiresPermission() {
        UserContext.CurrentUser teacher = new UserContext.CurrentUser(
                4002L, List.of("教师"), List.of("资源下载"), "全校");

        assertThatThrownBy(() -> service.initiate(5L, teacher))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("AC-63 当前阶段无评审权限：显式 403")
    void ac63_requiresStagePermission() {
        ReportEntity entity = entity(1L);
        when(reportMapper.findById(1L)).thenReturn(entity);
        UserContext.CurrentUser teacher = new UserContext.CurrentUser(
                4002L, List.of("教师"), List.of("资源下载"), "全校");

        assertThatThrownBy(() -> service.review(1L,
                new ReportReviewCmd("APPROVE", null), teacher))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    private static String progressJson(String stage1, String stage2, String stage3, String stage4)
            throws Exception {
        return new ObjectMapper().writeValueAsString(new ReviewProgressVO(0, null, false, List.of(
                new ReviewProgressVO.ReviewStage("院内初审", stage1, null, null, null),
                new ReviewProgressVO.ReviewStage("校领导审阅", stage2, null, null, null),
                new ReviewProgressVO.ReviewStage("外部专家评审", stage3, null, null, null),
                new ReviewProgressVO.ReviewStage("成果发布与归档", stage4, null, null, null))));
    }

    @Test
    @DisplayName("AC-63 意见录入参数非法/报告不存在：显式 400/404 且不写库")
    void ac63_addOpinionRejected() {
        assertThatThrownBy(() -> service.addOpinion(1L, new ReviewOpinionCmd(" ", "意见")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        assertThatThrownBy(() -> service.addOpinion(1L, new ReviewOpinionCmd("专家", null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);

        when(reportMapper.findById(9L)).thenReturn(null);
        assertThatThrownBy(() -> service.addOpinion(9L, new ReviewOpinionCmd("专家", "意见")))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
        verify(reportMapper, never()).updateReviewData(anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-63 意见数据损坏：显式失败，不覆盖原数据")
    void ac63_corruptOpinionsFailsExplicitly() {
        ReportEntity entity = entity(4L);
        entity.setReviewOpinionsJson("[broken");
        when(reportMapper.findById(4L)).thenReturn(entity);

        assertThatThrownBy(() -> service.addOpinion(4L, new ReviewOpinionCmd("专家", "意见")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("评审意见");
        verify(reportMapper, never()).updateReviewData(anyLong(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-63 评审接口：进度/意见读取与意见录入可用，报告不存在 404")
    void ac63_endpoints() throws Exception {
        when(reportMapper.findById(1L)).thenReturn(entity(1L));
        when(reportMapper.updateReviewData(eq(1L), anyString(), anyString())).thenReturn(1);

        mockMvc.perform(get("/api/v1/reports/1/review-progress"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.stages.length()").value(4))
                .andExpect(jsonPath("$.data.expertCount").value(3))
                .andExpect(jsonPath("$.data.viewed").value(true));

        mockMvc.perform(get("/api/v1/reports/1/review-opinions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].expertName").value("张教授"));

        mockMvc.perform(post("/api/v1/reports/1/review-opinions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expertName\":\"王教授\",\"opinionText\":\"建议补充数据来源\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.expertName").value("王教授"));

        when(reportMapper.findById(9L)).thenReturn(null);
        mockMvc.perform(get("/api/v1/reports/9/review-progress"))
                .andExpect(status().isNotFound());
    }
}
