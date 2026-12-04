package com.xjy.data.service;

import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.TagMergeMapper;
import com.xjy.data.model.MergeResultVO;
import com.xjy.data.model.TagMergeCommand;
import com.xjy.data.mq.TagChangedPublisher;
import com.xjy.data.stats.DashboardCache;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 标签合并：多选语义相同标签 → 指定保留标签 → 映射统一指向保留标签、被合并标签停用、记录版本、
 * 发布 tag-changed 事件（课程对齐与统计口径同步，AC-67/ASM-03）。合并不可逆，前端需显式确认（T143）。
 * Implements: spec.md#REQ-07、AC-67、ASM-03；plan.md#3.2 POST /api/v1/skill-tags/merge；
 * db-design.md#TABLE-20、TABLE-21、TABLE-22、REL-09。
 */
@Service
public class TagMergeService {

    private final SkillTagMapper skillTagMapper;
    private final TagMergeMapper tagMergeMapper;
    private final TagChangedPublisher tagChangedPublisher;
    private final DashboardCache dashboardCache;

    public TagMergeService(SkillTagMapper skillTagMapper, TagMergeMapper tagMergeMapper,
                           TagChangedPublisher tagChangedPublisher, DashboardCache dashboardCache) {
        this.skillTagMapper = skillTagMapper;
        this.tagMergeMapper = tagMergeMapper;
        this.tagChangedPublisher = tagChangedPublisher;
        this.dashboardCache = dashboardCache;
    }

    @Transactional
    public MergeResultVO merge(TagMergeCommand command, String operator) {
        List<Long> mergedTagIds = validate(command, operator);
        long keepTagId = command.keepTagId();

        int affectedMappingCount = tagMergeMapper.redirectMappings(mergedTagIds, keepTagId);
        tagMergeMapper.disableTags(mergedTagIds);
        for (Long mergedTagId : mergedTagIds) {
            tagMergeMapper.insertMergeLog(TagChangedPublisher.CHANGE_TYPE_MERGE, keepTagId,
                    mergedTagId, keepTagId, operator.trim());
        }
        tagChangedPublisher.publishMerge(keepTagId, mergedTagIds);
        dashboardCache.invalidate();
        return new MergeResultVO(keepTagId, mergedTagIds, affectedMappingCount);
    }

    private List<Long> validate(TagMergeCommand command, String operator) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "合并标签参数不能为空");
        }
        if (operator == null || operator.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "缺少操作人（X-User-Id）");
        }
        if (command.keepTagId() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "必须指定保留标签");
        }
        List<Long> mergedTagIds = command.mergedTagIds();
        if (mergedTagIds == null || mergedTagIds.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "被合并标签不能为空");
        }
        Set<Long> distinct = new HashSet<>();
        for (Long mergedTagId : mergedTagIds) {
            if (mergedTagId == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "被合并标签不能为空");
            }
            if (mergedTagId.equals(command.keepTagId())) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "合并标签不能包含保留标签");
            }
            if (!distinct.add(mergedTagId)) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "被合并标签重复：" + mergedTagId);
            }
        }
        if (skillTagMapper.findById(command.keepTagId()) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND,
                    "保留标签不存在: " + command.keepTagId());
        }
        for (Long mergedTagId : mergedTagIds) {
            if (skillTagMapper.findById(mergedTagId) == null) {
                throw new ApiException(ErrorCode.NOT_FOUND, "被合并标签不存在: " + mergedTagId);
            }
        }
        return List.copyOf(mergedTagIds);
    }
}
