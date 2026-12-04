package com.xjy.data.service;

import com.xjy.data.mapper.InternalTagMapper;
import com.xjy.data.model.TagSyncSourceVO;
import org.springframework.stereotype.Service;

/**
 * 课程侧标签同步源只读服务：产业技能标签 + 标准技能标签。
 * Implements: spec.md#REQ-53、REQ-07；plan.md#3.2 `/internal/data/tags`。
 */
@Service
public class InternalTagService {

    private final InternalTagMapper internalTagMapper;

    public InternalTagService(InternalTagMapper internalTagMapper) {
        this.internalTagMapper = internalTagMapper;
    }

    public TagSyncSourceVO syncSource() {
        return new TagSyncSourceVO(internalTagMapper.listIndustryTags(),
                internalTagMapper.listStdTags());
    }
}
