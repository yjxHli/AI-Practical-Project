package com.xjy.data.quality;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.CleanRuleMapper;
import com.xjy.data.model.CleanRuleUpdateCommand;
import com.xjy.data.model.CleanRuleVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T296：清洗规则配置测试（AC-94）。
 * 依据：spec.md#REQ-76、AC-94；plan.md#1.4 AD-16；db-design.md#TABLE-43。
 */
class CleanRuleServiceTest {

    private final CleanRuleMapper cleanRuleMapper = mock(CleanRuleMapper.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private CleanRuleService service;

    @BeforeEach
    void setUp() {
        service = new CleanRuleService(cleanRuleMapper, new ObjectMapper(), clock);
    }

    @Test
    @DisplayName("AC-94 规则列表：返回内置四类规则（去空/去重/异常值/格式归一）及启停与参数")
    void ac94_listRules() {
        when(cleanRuleMapper.findAll()).thenReturn(List.of(
                new CleanRuleMapper.RuleRow("TRIM", "去空", true, null, "admin",
                        LocalDateTime.of(2026, 11, 27, 9, 0)),
                new CleanRuleMapper.RuleRow("DEDUP", "去重", true, null, null, null),
                new CleanRuleMapper.RuleRow("OUTLIER", "异常值处理", false, "{\"min\":1,\"max\":120}",
                        "analyst", LocalDateTime.of(2026, 11, 27, 10, 0)),
                new CleanRuleMapper.RuleRow("NORMALIZE", "格式归一", true, null, null, null)));

        List<CleanRuleVO> rules = service.list();

        assertThat(rules).extracting(CleanRuleVO::ruleCode)
                .containsExactly("TRIM", "DEDUP", "OUTLIER", "NORMALIZE");
        assertThat(rules.get(2).enabled()).isFalse();
        assertThat(rules.get(2).params()).isEqualTo("{\"min\":1,\"max\":120}");
        assertThat(rules.get(0).updatedBy()).isEqualTo("admin");
    }

    @Test
    @DisplayName("AC-94 启停与参数维护：保存启用状态/参数并记录变更人与时间")
    void ac94_updateRuleRecordsChangeTrace() {
        when(cleanRuleMapper.update(eq("OUTLIER"), eq(false), eq("{\"min\":1,\"max\":100}"),
                eq("analyst"), eq(LocalDateTime.of(2026, 11, 28, 10, 30)))).thenReturn(1);

        CleanRuleVO updated = service.update(
                new CleanRuleUpdateCommand("OUTLIER", false, "{\"min\":1,\"max\":100}"), "analyst");

        assertThat(updated.ruleCode()).isEqualTo("OUTLIER");
        assertThat(updated.ruleName()).isEqualTo("异常值处理");
        assertThat(updated.enabled()).isFalse();
        assertThat(updated.params()).isEqualTo("{\"min\":1,\"max\":100}");
        assertThat(updated.updatedBy()).isEqualTo("analyst");
        assertThat(updated.updatedAt()).isEqualTo(LocalDateTime.of(2026, 11, 28, 10, 30));
    }

    @Test
    @DisplayName("AC-94 规则参数非法显式拒绝保存（未知规则/缺启用状态/JSON 非法/阈值区间颠倒）")
    void ac94_invalidRuleConfigRejected() {
        assertRejected(new CleanRuleUpdateCommand("UNKNOWN", true, null));
        assertRejected(new CleanRuleUpdateCommand("TRIM", null, null));
        assertRejected(new CleanRuleUpdateCommand("DEDUP", true, "{not-json"));
        assertRejected(new CleanRuleUpdateCommand("OUTLIER", true, "{\"min\":100,\"max\":1}"));
        assertRejected(new CleanRuleUpdateCommand("OUTLIER", true, "{\"min\":\"低\",\"max\":100}"));

        verify(cleanRuleMapper, never()).update(anyString(), any(Boolean.class), any(), anyString(),
                any(LocalDateTime.class));
    }

    @Test
    @DisplayName("AC-94 规则未配置：更新时显式 404，不静默成功")
    void ac94_ruleNotConfigured() {
        when(cleanRuleMapper.update(eq("TRIM"), eq(true), any(), anyString(), any(LocalDateTime.class)))
                .thenReturn(0);

        assertThatThrownBy(() -> service.update(new CleanRuleUpdateCommand("TRIM", true, null), "admin"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private void assertRejected(CleanRuleUpdateCommand command) {
        assertThatThrownBy(() -> service.update(command, "analyst"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
