package com.xjy.data.quality;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.CleanRuleMapper;
import com.xjy.data.model.CleanRuleUpdateCommand;
import com.xjy.data.model.CleanRuleVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 清洗规则配置：内置四类规则（去空/去重/异常值/格式归一）启停与参数维护，变更记录操作人与时间；
 * 未知规则、缺启用状态、参数非法（含异常值阈值区间颠倒）显式拒绝保存。
 * Implements: spec.md#REQ-76、AC-94；plan.md#1.4 AD-16、#3.2 /api/v1/quality/rules。
 */
@Service
public class CleanRuleService {

    private static final Map<String, String> BUILTIN_RULES = builtinRules();
    private static final String OPERATOR_SYSTEM = "SYSTEM";

    private final CleanRuleMapper cleanRuleMapper;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public CleanRuleService(CleanRuleMapper cleanRuleMapper, ObjectMapper objectMapper, Clock clock) {
        this.cleanRuleMapper = cleanRuleMapper;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public List<CleanRuleVO> list() {
        return cleanRuleMapper.findAll().stream()
                .map(row -> new CleanRuleVO(row.ruleCode(), row.ruleName(),
                        Boolean.TRUE.equals(row.enabled()), row.params(), row.updatedBy(),
                        row.updatedAt()))
                .toList();
    }

    @Transactional
    public CleanRuleVO update(CleanRuleUpdateCommand command, String updatedBy) {
        String ruleCode = requireRuleCode(command);
        if (command.enabled() == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "清洗规则缺少启用状态：" + ruleCode);
        }
        String params = trimToNull(command.params());
        validateParams(ruleCode, params);
        String operator = updatedBy == null || updatedBy.isBlank()
                ? OPERATOR_SYSTEM : updatedBy.trim();
        LocalDateTime updatedAt = LocalDateTime.now(clock);
        int rows = cleanRuleMapper.update(ruleCode, command.enabled(), params, operator, updatedAt);
        if (rows == 0) {
            throw new ApiException(ErrorCode.NOT_FOUND, "清洗规则未配置：" + ruleCode);
        }
        return new CleanRuleVO(ruleCode, BUILTIN_RULES.get(ruleCode), command.enabled(), params,
                operator, updatedAt);
    }

    private static String requireRuleCode(CleanRuleUpdateCommand command) {
        if (command == null || command.ruleCode() == null || command.ruleCode().isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "清洗规则编码不能为空");
        }
        String ruleCode = command.ruleCode().trim();
        if (!BUILTIN_RULES.containsKey(ruleCode)) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "未知清洗规则：" + ruleCode);
        }
        return ruleCode;
    }

    /** 参数必须为 JSON 对象；异常值规则校验 min/max 为数值且 min ≤ max。 */
    private void validateParams(String ruleCode, String params) {
        if (params == null) {
            return;
        }
        JsonNode node;
        try {
            node = objectMapper.readTree(params);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "清洗规则参数必须是合法 JSON：" + ex.getOriginalMessage());
        }
        if (node == null || !node.isObject()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "清洗规则参数必须是 JSON 对象");
        }
        if (!"OUTLIER".equals(ruleCode)) {
            return;
        }
        Double min = numericBound(node, "min");
        Double max = numericBound(node, "max");
        if (min != null && max != null && min > max) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "异常值规则阈值区间非法：min 不得大于 max");
        }
    }

    private static Double numericBound(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isNumber()) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "异常值规则参数 " + field + " 必须为数值");
        }
        return value.asDouble();
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static Map<String, String> builtinRules() {
        Map<String, String> rules = new LinkedHashMap<>();
        rules.put("TRIM", "去空");
        rules.put("DEDUP", "去重");
        rules.put("OUTLIER", "异常值处理");
        rules.put("NORMALIZE", "格式归一");
        return java.util.Collections.unmodifiableMap(rules);
    }
}
