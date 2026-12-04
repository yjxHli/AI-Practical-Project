package com.xjy.curriculum.client;

import com.xjy.curriculum.model.IndustryTagHeat;
import com.xjy.curriculum.model.TagSyncSource;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.List;

/**
 * data-service 内部接口客户端（OpenFeign，不经网关）：课程侧标签同步源与产业标签热度。
 * 超时/不可用由调用方显式失败（UH-17），禁止空集合参与同步或提示生成。
 * Implements: spec.md#REQ-53、REQ-54；plan.md#3.2 `/internal/data/tags`、`/industry-tag-heat`。
 */
@FeignClient(name = "data-service")
public interface IndustryTagClient {

    @GetMapping("/internal/data/tags")
    TagSyncSource fetch();

    @GetMapping("/internal/data/industry-tag-heat")
    List<IndustryTagHeat> fetchHeat();
}
