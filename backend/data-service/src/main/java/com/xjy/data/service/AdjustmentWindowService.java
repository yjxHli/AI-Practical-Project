package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.context.UserContext;
import com.xjy.data.mapper.AdjustmentWindowMapper;
import com.xjy.data.model.AdjustmentWindowEntity;
import com.xjy.data.model.AdjustmentWindowStartCommand;
import com.xjy.data.model.ReviewCommand;
import com.xjy.data.model.WindowVO;
import com.xjy.data.model.WindowVO.ReviewStageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 调整窗口与四级评审：读取真实阶段状态、当前阶段通过/驳回并持久化审批人/意见/时间。
 * 仅具备「建议审阅确认」权限点的账号可操作当前阶段；驳回必填意见。
 * 未配置窗口显式 404；评审进度 JSON 缺失为空列表，损坏显式失败。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@Service
public class AdjustmentWindowService {

    private static final String PERMISSION_REVIEW = "建议审阅确认";
    private static final String ACTION_APPROVE = "APPROVE";
    private static final String ACTION_REJECT = "REJECT";
    private static final String STATUS_PENDING = "待评审";
    private static final String STATUS_ACTIVE = "进行中";
    private static final String STATUS_APPROVED = "已通过";
    private static final String STATUS_REJECTED = "已驳回";
    private static final String STATUS_COMPLETED = "评审完成";
    private static final int MAX_OPINION_LENGTH = 500;
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AdjustmentWindowMapper adjustmentWindowMapper;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public AdjustmentWindowService(AdjustmentWindowMapper adjustmentWindowMapper,
                                   ObjectMapper objectMapper, Clock clock) {
        this.adjustmentWindowMapper = adjustmentWindowMapper;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public WindowVO window() {
        AdjustmentWindowEntity entity = requireWindow();
        return toVO(entity, normalizedStages(entity.getReviewStagesJson()));
    }

    private WindowVO toVO(AdjustmentWindowEntity entity, List<ReviewStageVO> stages) {
        int currentIndex = currentIndex(stages);
        String currentStage = stages.isEmpty()
                ? entity.getCurrentStage()
                : (currentIndex < 0 ? STATUS_COMPLETED : stages.get(currentIndex).reviewLevel());
        int pendingCount = currentIndex < 0 ? 0 : (int) adjustmentWindowMapper.countPendingSuggestions();
        return new WindowVO(entity.getWindowName(),
                entity.getStartDate() == null ? null : entity.getStartDate().toString(),
                entity.getEndDate() == null ? null : entity.getEndDate().toString(),
                currentStage, displayStages(stages, currentIndex, pendingCount));
    }

    /**
     * 当前阶段通过/驳回：通过后进入下一阶段，驳回后停留当前阶段；操作人/意见/时间写入阶段 JSON。
     */
    public WindowVO review(ReviewCommand command, UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (!user.permPoints().contains(PERMISSION_REVIEW)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少建议审阅确认权限");
        }
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审参数不能为空");
        }
        String action = command.action() == null
                ? "" : command.action().trim().toUpperCase(Locale.ROOT);
        if (!ACTION_APPROVE.equals(action) && !ACTION_REJECT.equals(action)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审动作仅支持通过或驳回");
        }
        String opinion = command.opinion() == null ? null : command.opinion().trim();
        if (opinion != null && opinion.isEmpty()) {
            opinion = null;
        }
        if (ACTION_REJECT.equals(action) && opinion == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "驳回须填写评审意见");
        }
        if (opinion != null && opinion.length() > MAX_OPINION_LENGTH) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审意见不能超过 500 字");
        }

        AdjustmentWindowEntity entity = requireWindow();
        List<ReviewStageVO> stages = normalizedStages(entity.getReviewStagesJson());
        if (stages.isEmpty()) {
            throw new ApiException(ErrorCode.CONFLICT, "调整窗口未配置评审阶段");
        }
        int currentIndex = currentIndex(stages);
        if (currentIndex < 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审已完成，无需重复操作");
        }
        ReviewStageVO stage = stages.get(currentIndex);
        if (command.stageOrder() == null || command.stageOrder() != stage.stageOrder()) {
            throw new ApiException(ErrorCode.CONFLICT, "仅当前评审阶段可操作");
        }

        boolean approved = ACTION_APPROVE.equals(action);
        stages.set(currentIndex, new ReviewStageVO(stage.stageOrder(), stage.reviewLevel(),
                approved ? STATUS_APPROVED : STATUS_REJECTED,
                LocalDateTime.now(clock).format(TIME_FORMAT),
                stage.owner(), stage.pendingCount(), opinion, String.valueOf(user.userId())));

        int nextIndex = currentIndex(stages);
        List<ReviewStageVO> normalized = displayStages(stages, nextIndex, null);
        String nextStage = nextIndex < 0 ? STATUS_COMPLETED : stages.get(nextIndex).reviewLevel();
        int updated = adjustmentWindowMapper.updateProgress(entity.getId(), nextStage,
                writeStages(normalized));
        if (updated != 1) {
            throw new IllegalStateException("评审进度更新失败：windowId=" + entity.getId());
        }
        return toVO(entity, normalized);
    }

    /**
     * 发起新的评审主题：新建调整窗口（最新窗口展示），继承最近窗口的阶段模板并重置进度。
     * 旧窗口保留在数据库中，便于历史追溯。
     */
    public WindowVO start(AdjustmentWindowStartCommand command, UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (!user.permPoints().contains(PERMISSION_REVIEW)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少建议审阅确认权限");
        }
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审参数不能为空");
        }
        String windowName = command.windowName() == null ? "" : command.windowName().trim();
        if (windowName.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审主题不能为空");
        }
        if (windowName.length() > 128) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "评审主题不能超过 128 字");
        }
        LocalDate startDate = parseDate(command.startDate(), "开始日期");
        LocalDate endDate = parseDate(command.endDate(), "结束日期");
        AdjustmentWindowEntity latest = adjustmentWindowMapper.findLatest();
        if (startDate == null) {
            startDate = latest != null && latest.getStartDate() != null
                    ? latest.getStartDate() : LocalDate.now();
        }
        if (endDate == null) {
            endDate = latest != null && latest.getEndDate() != null
                    ? latest.getEndDate() : LocalDate.of(LocalDate.now().getYear(), 12, 31);
        }
        if (startDate.isAfter(endDate)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "开始日期不能晚于结束日期");
        }
        List<ReviewStageVO> template = latest == null
                ? defaultStages() : normalizedStages(latest.getReviewStagesJson());
        if (template.isEmpty()) {
            template = defaultStages();
        }
        List<ReviewStageVO> reset = new ArrayList<>(template.size());
        for (int index = 0; index < template.size(); index++) {
            ReviewStageVO stage = template.get(index);
            reset.add(new ReviewStageVO(stage.stageOrder(), stage.reviewLevel(),
                    index == 0 ? STATUS_ACTIVE : STATUS_PENDING,
                    null, stage.owner(), 0, null, null));
        }
        AdjustmentWindowEntity entity = new AdjustmentWindowEntity();
        entity.setWindowName(windowName);
        entity.setStartDate(startDate);
        entity.setEndDate(endDate);
        entity.setCurrentStage(reset.get(0).reviewLevel());
        entity.setReviewStagesJson(writeStages(reset));
        adjustmentWindowMapper.insert(entity);
        return toVO(entity, reset);
    }

    /**
     * 重新发起调整建议评审：保留窗口与阶段名称/负责人，清空审批记录并把首个阶段置为进行中。
     */
    public WindowVO restart(UserContext.CurrentUser user) {
        if (user == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少登录用户上下文");
        }
        if (!user.permPoints().contains(PERMISSION_REVIEW)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "缺少建议审阅确认权限");
        }
        AdjustmentWindowEntity entity = requireWindow();
        List<ReviewStageVO> stages = normalizedStages(entity.getReviewStagesJson());
        if (stages.isEmpty()) {
            throw new ApiException(ErrorCode.CONFLICT, "调整窗口未配置评审阶段");
        }
        List<ReviewStageVO> reset = new ArrayList<>(stages.size());
        for (int index = 0; index < stages.size(); index++) {
            ReviewStageVO stage = stages.get(index);
            reset.add(new ReviewStageVO(stage.stageOrder(), stage.reviewLevel(),
                    index == 0 ? STATUS_ACTIVE : STATUS_PENDING,
                    null, stage.owner(), 0, null, null));
        }
        String currentStage = reset.get(0).reviewLevel();
        int updated = adjustmentWindowMapper.updateProgress(entity.getId(), currentStage,
                writeStages(reset));
        if (updated != 1) {
            throw new IllegalStateException("评审进度重置失败：windowId=" + entity.getId());
        }
        return toVO(entity, reset);
    }

    private static List<ReviewStageVO> defaultStages() {
        return List.of(
                new ReviewStageVO(1, "系初审", STATUS_PENDING, null, null, 0, null, null),
                new ReviewStageVO(2, "课程委员会", STATUS_PENDING, null, null, 0, null, null),
                new ReviewStageVO(3, "院学术委员会", STATUS_PENDING, null, null, 0, null, null),
                new ReviewStageVO(4, "校长办公会", STATUS_PENDING, null, null, 0, null, null));
    }

    private static LocalDate parseDate(String value, String label) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "格式应为 yyyy-MM-dd");
        }
    }

    private AdjustmentWindowEntity requireWindow() {
        AdjustmentWindowEntity entity = adjustmentWindowMapper.findLatest();
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "尚未配置调整窗口");
        }
        return entity;
    }

    /** 解析并归一化阶段：补齐阶段序号、统一历史状态文案。 */
    private List<ReviewStageVO> normalizedStages(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        List<ReviewStageVO> parsed;
        try {
            parsed = objectMapper.readValue(json, new TypeReference<List<ReviewStageVO>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("评审进度 JSON 解析失败", ex);
        }
        List<ReviewStageVO> normalized = new ArrayList<>(parsed.size());
        for (int index = 0; index < parsed.size(); index++) {
            ReviewStageVO stage = parsed.get(index);
            int order = stage.stageOrder() > 0 ? stage.stageOrder() : index + 1;
            normalized.add(new ReviewStageVO(order, stage.reviewLevel(),
                    normalizeStatus(stage.reviewStatus()), stage.reviewTime(), stage.owner(),
                    stage.pendingCount(), stage.reviewOpinion(), stage.operator()));
        }
        return normalized;
    }

    /** 展示态：当前阶段显示“进行中”（已驳回保持驳回），其余未完成阶段显示“待评审”。 */
    private static List<ReviewStageVO> displayStages(List<ReviewStageVO> stages, int currentIndex,
                                                     Integer pendingCount) {
        List<ReviewStageVO> display = new ArrayList<>(stages.size());
        for (int index = 0; index < stages.size(); index++) {
            ReviewStageVO stage = stages.get(index);
            String status = stage.reviewStatus();
            if (index == currentIndex) {
                if (!STATUS_REJECTED.equals(status)) {
                    status = STATUS_ACTIVE;
                }
            } else if (STATUS_ACTIVE.equals(status)) {
                status = STATUS_PENDING;
            }
            Integer stagePending;
            if (pendingCount == null) {
                stagePending = stage.pendingCount();
            } else {
                stagePending = index == currentIndex ? pendingCount : 0;
            }
            display.add(new ReviewStageVO(stage.stageOrder(), stage.reviewLevel(), status,
                    stage.reviewTime(), stage.owner(), stagePending, stage.reviewOpinion(),
                    stage.operator()));
        }
        return display;
    }

    private static int currentIndex(List<ReviewStageVO> stages) {
        for (int index = 0; index < stages.size(); index++) {
            if (!STATUS_APPROVED.equals(stages.get(index).reviewStatus())) {
                return index;
            }
        }
        return -1;
    }

    private static String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return STATUS_PENDING;
        }
        if (status.contains("驳回")) {
            return STATUS_REJECTED;
        }
        if (status.contains("完成") || status.contains("通过")) {
            return STATUS_APPROVED;
        }
        if (status.contains("进行") || status.contains("评审中")) {
            return STATUS_ACTIVE;
        }
        return STATUS_PENDING;
    }

    private String writeStages(List<ReviewStageVO> stages) {
        try {
            return objectMapper.writeValueAsString(stages);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("评审进度 JSON 序列化失败", ex);
        }
    }
}
