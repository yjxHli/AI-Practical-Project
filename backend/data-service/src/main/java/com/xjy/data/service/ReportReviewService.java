package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReportReviewCmd;
import com.xjy.data.model.ReviewOpinionCmd;
import com.xjy.data.model.ReviewOpinionVO;
import com.xjy.data.model.ReviewProgressVO;
import com.xjy.data.model.ReviewProgressVO.ReviewStage;
import com.xjy.data.model.WindowVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 报告评审与发布进度：院内初审 → 校领导审阅 → 外部专家评审 → 发布归档。
 * 读取/回写 review_progress_json，当前阶段支持通过/驳回；外部专家阶段需至少一条意见；
 * 最终阶段通过后报告状态置为已发布。专家意见追加到 review_opinions_json，并同步专家人数与查看状态。
 * 数据缺失按空展示，JSON 损坏显式失败（不静默降级）。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review`。
 */
@Service
public class ReportReviewService {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final TypeReference<List<ReviewOpinionVO>> OPINIONS_TYPE =
            new TypeReference<>() {
            };
    private static final String ACTION_APPROVE = "APPROVE";
    private static final String ACTION_REJECT = "REJECT";
    private static final String STATUS_PENDING = "待评审";
    private static final String STATUS_ACTIVE = "进行中";
    private static final String STATUS_APPROVED = "已通过";
    private static final String STATUS_REJECTED = "已驳回";
    private static final String STATUS_COMPLETED = "已完成";
    private static final String REPORT_STATUS_REVIEWING = "REVIEWING";
    private static final String REPORT_STATUS_PUBLISHED = "PUBLISHED";
    private static final int MAX_OPINION_LENGTH = 500;
    private static final Set<String> STAGE_PRELIMINARY = Set.of("报告编制", "报告审阅");
    private static final Set<String> STAGE_REVIEW = Set.of("报告审阅");
    private static final Set<String> STAGE_EXPERT = Set.of("报告审阅", "评审意见");

    private final ReportMapper reportMapper;
    private final ObjectMapper objectMapper;
    private final AdjustmentWindowService adjustmentWindowService;

    public ReportReviewService(ReportMapper reportMapper, ObjectMapper objectMapper,
                               AdjustmentWindowService adjustmentWindowService) {
        this.reportMapper = reportMapper;
        this.objectMapper = objectMapper;
        this.adjustmentWindowService = adjustmentWindowService;
    }

    public ReviewProgressVO progress(long id) {
        ReviewProgressVO progress = parseProgress(requireReport(id).getReviewProgressJson());
        if (progress == null) {
            return new ReviewProgressVO(null, null, false, List.of());
        }
        return progress.stages() == null
                ? new ReviewProgressVO(progress.expertCount(), progress.opinionDeadline(),
                progress.viewed(), List.of())
                : progress;
    }

    public List<ReviewOpinionVO> opinions(long id) {
        return parseOpinions(requireReport(id).getReviewOpinionsJson());
    }

    /**
     * 发起报告评审：为未初始化的历史报告补写四级评审进度；已初始化则原样返回（幂等）。
     * 调整窗口评审已完成时，院内初审继承其通过时间并置为已通过。
     */
    @Transactional
    public ReviewProgressVO initiate(long id, UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (!hasAny(user, Set.of("报告编制", "报告审阅"))) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少报告编制/审阅权限");
        }
        ReportEntity entity = requireReport(id);
        ReviewProgressVO existing = parseProgress(entity.getReviewProgressJson());
        if (existing != null && existing.stages() != null && !existing.stages().isEmpty()) {
            return existing;
        }

        boolean preliminaryApproved = false;
        String approvedAt = null;
        try {
            WindowVO window = adjustmentWindowService.window();
            if ("评审完成".equals(window.currentStage())) {
                preliminaryApproved = true;
                approvedAt = ReportReviewProgressFactory.lastReviewTime(window);
            }
        } catch (ApiException ex) {
            if (ex.getErrorCode() != ErrorCode.NOT_FOUND) {
                throw ex;
            }
        }
        String progressJson = ReportReviewProgressFactory.initialJson(
                objectMapper, preliminaryApproved, approvedAt);
        if (reportMapper.updateReviewData(id, progressJson,
                entity.getReviewOpinionsJson()) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审进度初始化冲突，请刷新后重试");
        }
        reportMapper.updateStatus(id, REPORT_STATUS_REVIEWING);
        return parseProgress(progressJson);
    }

    /** 当前评审阶段通过/驳回：按阶段校验权限，外部专家阶段需已有意见，最终阶段通过后发布。 */
    @Transactional
    public ReviewProgressVO review(long id, ReportReviewCmd cmd, UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (cmd == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审参数不能为空");
        }
        String action = cmd.action() == null ? "" : cmd.action().trim().toUpperCase(Locale.ROOT);
        if (!ACTION_APPROVE.equals(action) && !ACTION_REJECT.equals(action)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审动作仅支持通过或驳回");
        }
        String opinion = trimToNull(cmd.opinion());
        if (ACTION_REJECT.equals(action) && opinion == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "驳回须填写评审意见");
        }
        if (opinion != null && opinion.length() > MAX_OPINION_LENGTH) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审意见不能超过 500 字");
        }

        ReportEntity entity = requireReport(id);
        ReviewProgressVO progress = parseProgress(entity.getReviewProgressJson());
        if (progress == null || progress.stages() == null || progress.stages().isEmpty()) {
            throw new ApiException(ErrorCode.CONFLICT, "报告评审进度未初始化");
        }
        List<ReviewStage> stages = new ArrayList<>(progress.stages());
        int currentIndex = currentIndex(stages);
        if (currentIndex < 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审已完成，无需重复操作");
        }
        if (!hasPermission(user, currentIndex)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "当前阶段无评审权限");
        }
        boolean approved = ACTION_APPROVE.equals(action);
        if (approved && currentIndex == 2
                && parseOpinions(entity.getReviewOpinionsJson()).isEmpty()) {
            throw new ApiException(ErrorCode.CONFLICT, "外部专家评审需至少录入一条评审意见");
        }

        ReviewStage stage = stages.get(currentIndex);
        stages.set(currentIndex, new ReviewStage(stage.reportReviewStage(),
                approved ? STATUS_APPROVED : STATUS_REJECTED,
                LocalDateTime.now().format(TIMESTAMP), "用户 " + user.userId(), opinion));

        int nextIndex = currentIndex(stages);
        for (int index = 0; index < stages.size(); index++) {
            ReviewStage item = stages.get(index);
            String status = item.reviewStatus();
            if (index == nextIndex) {
                if (!STATUS_REJECTED.equals(status)) {
                    status = STATUS_ACTIVE;
                }
            } else if (index > nextIndex && STATUS_ACTIVE.equals(status)) {
                status = STATUS_PENDING;
            }
            if (!status.equals(item.reviewStatus())) {
                stages.set(index, new ReviewStage(item.reportReviewStage(), status,
                        item.reviewTime(), item.reviewer(), item.opinion()));
            }
        }

        ReviewProgressVO updated = new ReviewProgressVO(progress.expertCount(),
                progress.opinionDeadline(), progress.viewed(), stages);
        if (reportMapper.updateReviewData(id, writeProgress(updated),
                entity.getReviewOpinionsJson()) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审进度写入冲突，请刷新后重试");
        }
        reportMapper.updateStatus(id, nextIndex < 0 ? REPORT_STATUS_PUBLISHED : REPORT_STATUS_REVIEWING);
        return updated;
    }

    public ReviewOpinionVO addOpinion(long id, ReviewOpinionCmd cmd) {
        String expertName = requireText(cmd == null ? null : cmd.expertName(), "专家姓名");
        String opinionText = requireText(cmd == null ? null : cmd.opinionText(), "评审意见");
        ReportEntity entity = requireReport(id);

        List<ReviewOpinionVO> opinions = new ArrayList<>(parseOpinions(entity.getReviewOpinionsJson()));
        ReviewOpinionVO created = new ReviewOpinionVO(expertName, opinionText,
                LocalDateTime.now().format(TIMESTAMP));
        opinions.add(created);
        String opinionsJson = writeOpinions(opinions);

        String progressJson = entity.getReviewProgressJson();
        ReviewProgressVO progress = parseProgress(progressJson);
        if (progress != null) {
            int expertCount = (int) opinions.stream()
                    .map(ReviewOpinionVO::expertName).distinct().count();
            progressJson = writeProgress(new ReviewProgressVO(expertCount,
                    progress.opinionDeadline(), true, progress.stages()));
        }
        if (reportMapper.updateReviewData(id, progressJson, opinionsJson) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审意见写入冲突，请刷新后重试");
        }
        return created;
    }

    private ReviewProgressVO parseProgress(String json) {
        if (json == null || json.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(json, ReviewProgressVO.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审进度数据损坏", ex);
        }
    }

    private String writeProgress(ReviewProgressVO progress) {
        try {
            return objectMapper.writeValueAsString(progress);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审进度序列化失败", ex);
        }
    }

    private List<ReviewOpinionVO> parseOpinions(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, OPINIONS_TYPE);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审意见数据损坏", ex);
        }
    }

    private String writeOpinions(List<ReviewOpinionVO> opinions) {
        try {
            return objectMapper.writeValueAsString(opinions);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审意见序列化失败", ex);
        }
    }

    private static int currentIndex(List<ReviewStage> stages) {
        for (int index = 0; index < stages.size(); index++) {
            String status = stages.get(index).reviewStatus();
            if (!STATUS_APPROVED.equals(status) && !STATUS_COMPLETED.equals(status)) {
                return index;
            }
        }
        return -1;
    }

    private static boolean hasAny(UserContext.CurrentUser user, Set<String> required) {
        return user.permPoints().stream().anyMatch(required::contains);
    }

    private static boolean hasPermission(UserContext.CurrentUser user, int stageIndex) {
        Set<String> required = switch (stageIndex) {
            case 0 -> STAGE_PRELIMINARY;
            case 2 -> STAGE_EXPERT;
            default -> STAGE_REVIEW;
        };
        return user.permPoints().stream().anyMatch(required::contains);
    }

    private ReportEntity requireReport(long id) {
        ReportEntity entity = reportMapper.findById(id);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "报告不存在: " + id);
        }
        return entity;
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
        return value.trim();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
