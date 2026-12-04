package com.xjy.data.controller;

import com.xjy.data.model.NotificationVO;
import com.xjy.data.model.SyncStatusVO;
import com.xjy.data.service.GlobalStatusService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 全局功能接口（非搜索部分）：数据更新通知、数据同步状态。
 * 搜索接口由 GlobalSearchController 统一提供，此处不重复实现。
 * Implements: plan.md#3.2 /api/v1/global/**；spec.md#REQ-40。
 */
@RestController
@RequestMapping("/api/v1/global")
public class GlobalController {

    private final GlobalStatusService globalStatusService;

    public GlobalController(GlobalStatusService globalStatusService) {
        this.globalStatusService = globalStatusService;
    }

    @GetMapping("/notifications")
    public Result<List<NotificationVO>> notifications() {
        return Result.success(globalStatusService.notifications());
    }

    @GetMapping("/data-sync-status")
    public Result<SyncStatusVO> syncStatus() {
        return Result.success(globalStatusService.syncStatus());
    }
}
