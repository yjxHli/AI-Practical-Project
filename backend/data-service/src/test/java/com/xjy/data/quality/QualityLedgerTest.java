package com.xjy.data.quality;

import com.xjy.data.mapper.CleanRuleMapper;
import com.xjy.data.mapper.QualityLedgerMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.QualityLedgerVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T296：质量处理台账与规则执行测试（AC-94）。
 * 依据：spec.md#REQ-76、AC-94；plan.md#1.4 AD-16；db-design.md#TABLE-44、LR-08。
 */
class QualityLedgerTest {

    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 28, 10, 30);

    private final QualityLedgerMapper ledgerMapper = mock(QualityLedgerMapper.class);
    private final CleanRuleMapper cleanRuleMapper = mock(CleanRuleMapper.class);
    private final QualityLedgerService ledgerService = new QualityLedgerService(ledgerMapper,
            Clock.fixed(Instant.parse("2026-11-28T02:30:00Z"), ZoneId.of("Asia/Shanghai")));
    private QualityRuleExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new QualityRuleExecutor(cleanRuleMapper, ledgerService);
    }

    @Test
    @DisplayName("AC-94 规则执行接入导入链路：启用规则按问题类型/数据量写台账，停用规则跳过")
    void ac94_executeWritesLedgerForEnabledRules() {
        when(cleanRuleMapper.findAll()).thenReturn(List.of(
                new CleanRuleMapper.RuleRow("TRIM", "去空", true, null, null, null),
                new CleanRuleMapper.RuleRow("DEDUP", "去重", true, null, null, null),
                new CleanRuleMapper.RuleRow("OUTLIER", "异常值处理", true, null, null, null),
                new CleanRuleMapper.RuleRow("NORMALIZE", "格式归一", false, null, null, null)));

        executor.execute("IMP-20261128-001",
                new QualityRuleExecutor.Counters(2, 1, 3, 4));

        ArgumentCaptor<QualityLedgerMapper.LedgerEntry> captor =
                ArgumentCaptor.forClass(QualityLedgerMapper.LedgerEntry.class);
        verify(ledgerMapper, times(3)).insert(captor.capture());
        List<QualityLedgerMapper.LedgerEntry> entries = captor.getAllValues();

        assertThat(entries).extracting(QualityLedgerMapper.LedgerEntry::getIssueType)
                .containsExactly("MISSING", "DUPLICATE", "ABNORMAL");
        assertThat(entries.get(0).getRecordCount()).isEqualTo(1);
        assertThat(entries.get(1).getAction()).isEqualTo("标记重复");
        assertThat(entries.get(1).getRuleCode()).isEqualTo("DEDUP");
        assertThat(entries.get(2).getRecordCount()).isEqualTo(3);
        assertThat(entries.get(2).getHandledBy()).isEqualTo("SYSTEM");
        assertThat(entries.get(2).getHandledAt()).isEqualTo(NOW);
        assertThat(entries).extracting(QualityLedgerMapper.LedgerEntry::getIssueType)
                .doesNotContain("FORMAT");
    }

    @Test
    @DisplayName("AC-94 规则调整后下次导入生效：停用时跳过 FORMAT，启用后写入台账")
    void ac94_ruleChangeTakesEffectOnNextImport() {
        when(cleanRuleMapper.findAll()).thenReturn(List.of(
                rule("DEDUP", true), rule("NORMALIZE", false)));

        executor.execute("IMP-A", new QualityRuleExecutor.Counters(1, 0, 0, 3));

        ArgumentCaptor<QualityLedgerMapper.LedgerEntry> first =
                ArgumentCaptor.forClass(QualityLedgerMapper.LedgerEntry.class);
        verify(ledgerMapper).insert(first.capture());
        assertThat(first.getValue().getIssueType()).isEqualTo("DUPLICATE");

        clearInvocations(ledgerMapper);
        when(cleanRuleMapper.findAll()).thenReturn(List.of(
                rule("DEDUP", true), rule("NORMALIZE", true)));

        executor.execute("IMP-B", new QualityRuleExecutor.Counters(0, 0, 0, 3));

        ArgumentCaptor<QualityLedgerMapper.LedgerEntry> second =
                ArgumentCaptor.forClass(QualityLedgerMapper.LedgerEntry.class);
        verify(ledgerMapper).insert(second.capture());
        assertThat(second.getValue().getImportTaskCode()).isEqualTo("IMP-B");
        assertThat(second.getValue().getIssueType()).isEqualTo("FORMAT");
        assertThat(second.getValue().getRuleCode()).isEqualTo("NORMALIZE");
        assertThat(second.getValue().getRecordCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("AC-94 无问题数据且规则停用：不写任何台账行")
    void ac94_noIssuesNoLedger() {
        when(cleanRuleMapper.findAll()).thenReturn(List.of(
                new CleanRuleMapper.RuleRow("TRIM", "去空", false, null, null, null),
                new CleanRuleMapper.RuleRow("DEDUP", "去重", false, null, null, null)));

        executor.execute("IMP-20261128-002", new QualityRuleExecutor.Counters(0, 0, 0, 0));

        verify(ledgerMapper, never()).insert(any(QualityLedgerMapper.LedgerEntry.class));
    }

    private static CleanRuleMapper.RuleRow rule(String code, boolean enabled) {
        return new CleanRuleMapper.RuleRow(code, code, enabled, null, null, null);
    }

    @Test
    @DisplayName("AC-94 台账按批次查询：分页返回并透出问题类型/数据量/动作/处理人/时间")
    void ac94_queryLedgerByBatch() {
        when(ledgerMapper.countByBatch("IMP-20261128-001")).thenReturn(1L);
        when(ledgerMapper.pageByBatch("IMP-20261128-001", 10, 0)).thenReturn(List.of(
                new QualityLedgerMapper.LedgerRow(5L, "IMP-20261128-001", "ABNORMAL", 3,
                        "标记异常值", "OUTLIER", "SYSTEM", NOW)));

        PageVO<QualityLedgerVO> page = ledgerService.query("IMP-20261128-001", 1, 10);

        assertThat(page.total()).isEqualTo(1);
        assertThat(page.records()).containsExactly(new QualityLedgerVO(5L,
                "IMP-20261128-001", "ABNORMAL", 3, "标记异常值", "OUTLIER", "SYSTEM", NOW));
    }

    @Test
    @DisplayName("AC-94 台账查询分页参数非法：显式 400，不查询")
    void ac94_invalidLedgerPagingRejected() {
        assertThatThrownBy(() -> ledgerService.query("IMP-1", 0, 10))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> ledgerService.query("IMP-1", 1, 0))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verify(ledgerMapper, never()).countByBatch(any());
        verify(ledgerMapper, never()).pageByBatch(any(), anyLong(), anyLong());
    }

    @Test
    @DisplayName("AC-94 台账写入校验：缺批次/负数据量显式拒绝，不静默落库")
    void ac94_recordValidatesInput() {
        assertThatThrownBy(() -> ledgerService.record(" ", "MISSING", 1, "标记废弃", null, "SYSTEM"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> ledgerService.record("IMP-1", "MISSING", -1, "标记废弃", null, "SYSTEM"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verify(ledgerMapper, never()).insert(any(QualityLedgerMapper.LedgerEntry.class));
    }
}
