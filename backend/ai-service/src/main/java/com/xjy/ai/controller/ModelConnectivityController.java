package com.xjy.ai.controller;

import com.xjy.ai.model.ModelConnectionTestVO;
import com.xjy.ai.service.ModelConnectivityService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型连通性测试接口：在模型配置页对指定模型发起一次真实最小调用。
 * Implements: spec.md#REQ-67；plan.md#3.2 /api/v1/admin/models/{id}/test-connection。
 */
@RestController
@RequestMapping("/api/v1/admin/models")
public class ModelConnectivityController {

    private final ModelConnectivityService modelConnectivityService;

    public ModelConnectivityController(ModelConnectivityService modelConnectivityService) {
        this.modelConnectivityService = modelConnectivityService;
    }

    @PostMapping("/{id}/test-connection")
    public Result<ModelConnectionTestVO> testConnection(@PathVariable long id) {
        return Result.success(modelConnectivityService.test(id));
    }
}
