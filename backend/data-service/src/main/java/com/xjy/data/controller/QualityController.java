package com.xjy.data.controller;

import com.xjy.data.model.CleanRuleUpdateCommand;
import com.xjy.data.model.CleanRuleVO;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.QualityLedgerVO;
import com.xjy.data.quality.CleanRuleService;
import com.xjy.data.quality.QualityLedgerService;
import com.xjy.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 数据质量接口：清洗规则列表/启停与参数维护、质量处理台账查询；仅转发，业务规则在 Service。
 * Implements: spec.md#REQ-76、AC-94；plan.md#3.2 /api/v1/quality/rules、/api/v1/quality/ledger。
 */
@RestController
@RequestMapping("/api/v1/quality")
public class QualityController {

    private final CleanRuleService cleanRuleService;
    private final QualityLedgerService qualityLedgerService;

    public QualityController(CleanRuleService cleanRuleService,
                             QualityLedgerService qualityLedgerService) {
        this.cleanRuleService = cleanRuleService;
        this.qualityLedgerService = qualityLedgerService;
    }

    @GetMapping("/rules")
    public Result<List<CleanRuleVO>> rules() {
        return Result.success(cleanRuleService.list());
    }

    @PutMapping("/rules")
    public Result<CleanRuleVO> updateRule(@RequestBody CleanRuleUpdateCommand command,
                                          @RequestHeader(value = "X-User-Id", required = false)
                                          String updatedBy) {
        return Result.success(cleanRuleService.update(command, updatedBy));
    }

    @GetMapping("/ledger")
    public Result<PageVO<QualityLedgerVO>> ledger(
            @RequestParam(required = false) String batchId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int pageSize) {
        return Result.success(qualityLedgerService.query(batchId, page, pageSize));
    }
}
