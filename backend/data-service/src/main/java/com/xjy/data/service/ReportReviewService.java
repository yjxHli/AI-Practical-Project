package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.ReportMapper;
import com.xjy.data.model.ReportEntity;
import com.xjy.data.model.ReviewOpinionCmd;
import com.xjy.data.model.ReviewOpinionVO;
import com.xjy.data.model.ReviewProgressVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 报告评审与发布进度：读取 review_progress_json 展示四级流程与专家信息；
 * 外部专家只读查看并追加评审意见到 review_opinions_json（无状态修改等其他入口）。
 * 数据缺失按空展示，JSON 损坏显式失败（不静默降级）。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports/{id}/review-progress|review-opinions`。
 */
@Service
public class ReportReviewService {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final TypeReference<List<ReviewOpinionVO>> OPINIONS_TYPE =
            new TypeReference<>() {
            };

    private final ReportMapper reportMapper;
    private final ObjectMapper objectMapper;

    public ReportReviewService(ReportMapper reportMapper, ObjectMapper objectMapper) {
        this.reportMapper = reportMapper;
        this.objectMapper = objectMapper;
    }

    public ReviewProgressVO progress(long id) {
        ReportEntity entity = requireReport(id);
        String json = entity.getReviewProgressJson();
        if (json == null || json.isBlank()) {
            return new ReviewProgressVO(null, null, false, List.of());
        }
        try {
            ReviewProgressVO progress = objectMapper.readValue(json, ReviewProgressVO.class);
            return progress.stages() == null
                    ? new ReviewProgressVO(progress.expertCount(), progress.opinionDeadline(),
                    progress.viewed(), List.of())
                    : progress;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审进度数据损坏", ex);
        }
    }

    public List<ReviewOpinionVO> opinions(long id) {
        return parseOpinions(requireReport(id).getReviewOpinionsJson());
    }

    public ReviewOpinionVO addOpinion(long id, ReviewOpinionCmd cmd) {
        String expertName = requireText(cmd == null ? null : cmd.expertName(), "专家姓名");
        String opinionText = requireText(cmd == null ? null : cmd.opinionText(), "评审意见");
        ReportEntity entity = requireReport(id);

        List<ReviewOpinionVO> opinions = new ArrayList<>(parseOpinions(entity.getReviewOpinionsJson()));
        ReviewOpinionVO created = new ReviewOpinionVO(expertName, opinionText,
                LocalDateTime.now().format(TIMESTAMP));
        opinions.add(created);
        String json;
        try {
            json = objectMapper.writeValueAsString(opinions);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审意见序列化失败", ex);
        }
        if (reportMapper.updateReviewData(id, entity.getReviewProgressJson(), json) == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "评审意见写入冲突，请刷新后重试");
        }
        return created;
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
}
