package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.ReviewProgressVO;
import com.xjy.data.model.ReviewProgressVO.ReviewStage;
import com.xjy.data.model.WindowVO;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 报告四级评审进度初始化：院内初审（可继承调整建议评审）→ 校领导审阅 → 外部专家评审 → 发布归档。
 * Implements: spec.md#REQ-61、AC-63；plan.md#3.2 `/api/v1/reports`、`/review/initiate`。
 */
final class ReportReviewProgressFactory {

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private ReportReviewProgressFactory() {
    }

    static String initialJson(ObjectMapper objectMapper, boolean preliminaryApproved,
                              String approvedAt) {
        List<ReviewStage> stages = new ArrayList<>(4);
        stages.add(new ReviewStage("院内初审", preliminaryApproved ? "已通过" : "进行中",
                preliminaryApproved ? approvedAt : null,
                preliminaryApproved ? "专业调整建议四级评审" : null, null));
        stages.add(new ReviewStage("校领导审阅", preliminaryApproved ? "进行中" : "待评审",
                null, null, null));
        stages.add(new ReviewStage("外部专家评审", "待评审", null, null, null));
        stages.add(new ReviewStage("成果发布与归档", "待评审", null, null, null));
        try {
            return objectMapper.writeValueAsString(
                    new ReviewProgressVO(null, null, false, stages));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("报告评审进度初始化失败", ex);
        }
    }

    static String lastReviewTime(WindowVO window) {
        if (window == null || window.stages() == null || window.stages().isEmpty()) {
            return LocalDateTime.now().format(TIMESTAMP);
        }
        String time = window.stages().get(window.stages().size() - 1).reviewTime();
        return time == null || time.isBlank() ? LocalDateTime.now().format(TIMESTAMP) : time;
    }
}
