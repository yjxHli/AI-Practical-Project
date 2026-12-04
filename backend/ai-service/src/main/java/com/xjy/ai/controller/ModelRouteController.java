package com.xjy.ai.controller;

import com.xjy.ai.model.RoutePolicyCommand;
import com.xjy.ai.model.RoutePolicyVO;
import com.xjy.ai.service.ModelRouteService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型路由策略接口：主备配置/触发条件/启停。
 * Implements: plan.md#3.2 /api/v1/admin/models/route-policy；spec.md#REQ-68、AC-70。
 */
@RestController
@RequestMapping("/api/v1/admin/models")
public class ModelRouteController {

    private final ModelRouteService modelRouteService;

    public ModelRouteController(ModelRouteService modelRouteService) {
        this.modelRouteService = modelRouteService;
    }

    @GetMapping("/route-policy")
    public Result<RoutePolicyVO> getPolicy() {
        return Result.success(modelRouteService.currentPolicy());
    }

    @PutMapping("/route-policy")
    public Result<RoutePolicyVO> putPolicy(@RequestBody RoutePolicyCommand command) {
        return Result.success(modelRouteService.putPolicy(command));
    }
}
