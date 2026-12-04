package com.xjy.ai.client;

import com.xjy.ai.model.SuggestionInput;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * data-service 内部接口客户端（OpenFeign，不经网关）：建议生成分析输入。
 * 超时/不可用由调用方显式失败（UH-17），禁止空输入继续分析。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@FeignClient(name = "data-service")
public interface SuggestionInputClient {

    @GetMapping("/internal/data/suggestion-input")
    SuggestionInput fetch(@RequestParam("periodType") String periodType,
                          @RequestParam("periodValue") String periodValue);
}
