package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.data.model.SuggestionTypeCount;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 采纳建议：仅将建议状态 PENDING→CONFIRMED 并递增版本（乐观锁 409），
 * 不修改课程体系/课程/技能点（INV-05），单库本地事务（AD-08）。
 * Implements: spec.md#REQ-21、AC-26、INV-05；plan.md#1.2 UH-15、#3.2 `/suggestions/{id}/adopt`。
 */
@Service
public class SuggestionAdoptService {

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;

    public SuggestionAdoptService(SuggestionMapper suggestionMapper,
                                  SuggestionItemAssembler assembler) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
    }

    @Transactional
    public SuggestionItemVO adopt(long suggestionId) {
        SuggestionEntity current = suggestionMapper.findById(suggestionId);
        if (current == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "建议不存在: " + suggestionId);
        }
        if (!"PENDING".equals(current.getStatus())) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "建议当前状态不可采纳：" + current.getStatus());
        }
        int updated = suggestionMapper.adopt(suggestionId, current.getVersion());
        if (updated == 0) {
            throw new ApiException(ErrorCode.CONFLICT, "建议已被其他操作更新，请刷新后重试");
        }
        return assembler.toItem(current, "CONFIRMED", current.getVersion() + 1);
    }
}
