package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.EvidenceVO;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 查看建议依据：返回依据说明（accordingTo，依据 evidence_source 拆分）、数据依据标签与可选置信度。
 * 不存在的建议显式 404；字段缺失时不伪造（空集合/null）。
 * Implements: spec.md#REQ-48、AC-48；plan.md#3.2 `/suggestions/{id}/evidence`。
 */
@Service
public class SuggestionEvidenceService {

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;

    public SuggestionEvidenceService(SuggestionMapper suggestionMapper,
                                     SuggestionItemAssembler assembler) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
    }

    public EvidenceVO evidence(long suggestionId) {
        SuggestionEntity entity = suggestionMapper.findById(suggestionId);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "建议不存在: " + suggestionId);
        }
        return new EvidenceVO(entity.getSuggestionCode(), entity.getDescription(),
                splitAccordingTo(entity.getEvidenceSource()),
                assembler.parseDataTags(entity.getDataTagsJson()), entity.getConfidencePct());
    }

    private static List<String> splitAccordingTo(String evidenceSource) {
        if (evidenceSource == null || evidenceSource.isBlank()) {
            return List.of();
        }
        List<String> items = new ArrayList<>();
        for (String part : evidenceSource.split("[；;]")) {
            if (!part.isBlank()) {
                items.add(part.trim());
            }
        }
        return items;
    }
}
