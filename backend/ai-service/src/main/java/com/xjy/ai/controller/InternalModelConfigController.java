package com.xjy.ai.controller;

import com.xjy.ai.model.ApplyModelConfigCommand;
import com.xjy.ai.service.ModelAdminService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * ai-service 内部接口（不经网关）：复核通过后应用模型配置，仅 user-service 调用。
 * Implements: plan.md#3.2 /internal/ai/model-config/apply；spec.md#REQ-74、AC-92。
 */
@RestController
@RequestMapping("/internal/ai/model-config")
public class InternalModelConfigController {

    private final ModelAdminService modelAdminService;

    public InternalModelConfigController(ModelAdminService modelAdminService) {
        this.modelAdminService = modelAdminService;
    }

    @PostMapping("/apply")
    public Result<Void> apply(@RequestBody ApplyModelConfigCommand command) {
        modelAdminService.apply(command);
        return Result.success(null);
    }
}
