package com.xjy.data.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.AdjustmentWindowMapper;
import com.xjy.data.model.AdjustmentWindowEntity;
import com.xjy.data.model.WindowVO;
import com.xjy.data.model.WindowVO.ReviewStageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 调整窗口与多级评审进度：仅展示，不提供审批动作（C-11）。
 * 未配置窗口显式 404；评审进度 JSON 缺失为空列表，损坏显式失败。
 * Implements: spec.md#REQ-49、AC-49；plan.md#3.2 `/suggestions/adjustment-window`。
 */
@Service
public class AdjustmentWindowService {

    private final AdjustmentWindowMapper adjustmentWindowMapper;
    private final ObjectMapper objectMapper;

    public AdjustmentWindowService(AdjustmentWindowMapper adjustmentWindowMapper,
                                   ObjectMapper objectMapper) {
        this.adjustmentWindowMapper = adjustmentWindowMapper;
        this.objectMapper = objectMapper;
    }

    public WindowVO window() {
        AdjustmentWindowEntity entity = adjustmentWindowMapper.findLatest();
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "尚未配置调整窗口");
        }
        return new WindowVO(entity.getWindowName(),
                entity.getStartDate() == null ? null : entity.getStartDate().toString(),
                entity.getEndDate() == null ? null : entity.getEndDate().toString(),
                entity.getCurrentStage(), parseStages(entity.getReviewStagesJson()));
    }

    private List<ReviewStageVO> parseStages(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<ReviewStageVO>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("评审进度 JSON 解析失败", ex);
        }
    }
}
