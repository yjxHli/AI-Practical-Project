package com.xjy.data.quality;

import com.xjy.data.mapper.CleanRuleMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.stream.Collectors;

/**
 * 清洗规则执行：校验入库阶段按启用规则把问题数据写入质量处理台账（规则停用则跳过）；
 * 缺失记录由完整性校验产生，不属于四类清洗规则但同样入台账（MISSING）。
 * Implements: spec.md#REQ-76、AC-94；plan.md#1.4 AD-16。
 */
@Service
public class QualityRuleExecutor {

    private static final String HANDLED_BY_SYSTEM = "SYSTEM";

    private final CleanRuleMapper cleanRuleMapper;
    private final QualityLedgerService qualityLedgerService;

    public QualityRuleExecutor(CleanRuleMapper cleanRuleMapper,
                               QualityLedgerService qualityLedgerService) {
        this.cleanRuleMapper = cleanRuleMapper;
        this.qualityLedgerService = qualityLedgerService;
    }

    /** 单批次清洗结果计数（由校验入库阶段汇总）。 */
    public record Counters(int duplicates, int missingFields, int abnormalValues,
                           int normalizedFormats) {
    }

    public void execute(String importTaskCode, Counters counters) {
        if (importTaskCode == null || importTaskCode.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "清洗执行缺少批次编码");
        }
        if (counters == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "清洗执行缺少统计结果");
        }
        if (counters.missingFields() > 0) {
            qualityLedgerService.record(importTaskCode, "MISSING", counters.missingFields(),
                    "标记废弃", null, HANDLED_BY_SYSTEM);
        }
        Set<String> enabled = cleanRuleMapper.findAll().stream()
                .filter(rule -> Boolean.TRUE.equals(rule.enabled()))
                .map(CleanRuleMapper.RuleRow::ruleCode)
                .collect(Collectors.toSet());
        if (enabled.contains("DEDUP") && counters.duplicates() > 0) {
            qualityLedgerService.record(importTaskCode, "DUPLICATE", counters.duplicates(),
                    "标记重复", "DEDUP", HANDLED_BY_SYSTEM);
        }
        if (enabled.contains("OUTLIER") && counters.abnormalValues() > 0) {
            qualityLedgerService.record(importTaskCode, "ABNORMAL", counters.abnormalValues(),
                    "标记异常值", "OUTLIER", HANDLED_BY_SYSTEM);
        }
        if (enabled.contains("NORMALIZE") && counters.normalizedFormats() > 0) {
            qualityLedgerService.record(importTaskCode, "FORMAT", counters.normalizedFormats(),
                    "格式归一", "NORMALIZE", HANDLED_BY_SYSTEM);
        }
    }
}
