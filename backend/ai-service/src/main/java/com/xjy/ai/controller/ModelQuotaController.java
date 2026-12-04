package com.xjy.ai.controller;

import com.xjy.ai.model.QuotaCommand;
import com.xjy.ai.model.QuotaVO;
import com.xjy.ai.service.QuotaGuard;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模型配额接口：本周期配额/已用量查询与配额、预警阈值、通知方式配置。
 * Implements: plan.md#3.2 /api/v1/admin/models/{id}/quota；spec.md#REQ-69、AC-71。
 */
@RestController
@RequestMapping("/api/v1/admin/models")
public class ModelQuotaController {

    private final QuotaGuard quotaGuard;

    public ModelQuotaController(QuotaGuard quotaGuard) {
        this.quotaGuard = quotaGuard;
    }

    @GetMapping("/{id}/quota")
    public Result<QuotaVO> getQuota(@PathVariable long id) {
        return Result.success(quotaGuard.currentQuota(id));
    }

    @PutMapping("/{id}/quota")
    public Result<QuotaVO> updateQuota(@PathVariable long id,
                                       @RequestBody QuotaCommand command) {
        return Result.success(quotaGuard.updateQuota(id, command));
    }
}
