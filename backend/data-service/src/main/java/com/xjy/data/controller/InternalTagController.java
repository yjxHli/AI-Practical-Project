package com.xjy.data.controller;

import com.xjy.data.model.IndustryTagHeatVO;
import com.xjy.data.model.TagSyncSourceVO;
import com.xjy.data.service.IndustryTagHeatService;
import com.xjy.data.service.InternalTagService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 内部接口（OpenFeign，不经网关）：课程侧标签同步源与产业标签热度。
 * 返回原始 VO（非 Result 包装），与 curriculum-service IndustryTagClient 契约一致。
 * Implements: spec.md#REQ-53、REQ-54；plan.md#3.2 `/internal/data/tags`、`/industry-tag-heat`。
 */
@RestController
@RequestMapping("/internal/data")
public class InternalTagController {

    private final InternalTagService internalTagService;
    private final IndustryTagHeatService industryTagHeatService;

    public InternalTagController(InternalTagService internalTagService,
                                 IndustryTagHeatService industryTagHeatService) {
        this.internalTagService = internalTagService;
        this.industryTagHeatService = industryTagHeatService;
    }

    @GetMapping("/tags")
    public TagSyncSourceVO tags() {
        return internalTagService.syncSource();
    }

    @GetMapping("/industry-tag-heat")
    public List<IndustryTagHeatVO> industryTagHeat() {
        return industryTagHeatService.heat();
    }
}
