package com.xjy.data.service;

import com.xjy.data.service.ImportTaskStateMachine.Status;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T064：ImportTask 五态状态机表格驱动测试（合法/非法迁移矩阵、可重试失败、超时删除）。
 * Implements: spec.md#REQ-06、AC-55、AC-79；plan.md#2.2 导入任务状态机（v2.3 裁决）。
 */
class ImportTaskStateMachineTest {

    /** plan.md#2.2 状态图允许的全部迁移（测试侧独立定义，避免与实现同源）。 */
    private static final Set<String> LEGAL_TRANSITIONS = Set.of(
            "PENDING->PROCESSED", "PENDING->FAILED", "PROCESSED->ANALYZING",
            "ANALYZING->COMPLETED", "ANALYZING->FAILED", "FAILED->ANALYZING");

    private final ImportTaskStateMachine stateMachine = new ImportTaskStateMachine();

    static Stream<Arguments> transitionMatrix() {
        return Stream.of(Status.values()).flatMap(from -> Stream.of(Status.values())
                .map(to -> Arguments.of(from, to,
                        LEGAL_TRANSITIONS.contains(from.name() + "->" + to.name()))));
    }

    @ParameterizedTest(name = "[{index}] {0} → {1} 合法={2}")
    @MethodSource("transitionMatrix")
    @DisplayName("AC-55/AC-79 五态迁移矩阵逐格断言：仅状态图允许的迁移可通过")
    void ac55_ac79_transitionMatrix(Status from, Status to, boolean legal) {
        if (legal) {
            assertThat(stateMachine.assertTransition(from.name(), to.name())).isEqualTo(to);
            return;
        }
        assertThatThrownBy(() -> stateMachine.assertTransition(from.name(), to.name()))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT);
                    assertThat(ex.getMessage())
                            .contains("非法状态迁移")
                            .contains(from.name())
                            .contains(to.name());
                });
    }

    @Test
    @DisplayName("AC-55 上传完成→人工确认：待处理流转为已处理")
    void ac55_pendingToProcessed_onManualConfirm() {
        assertThat(stateMachine.assertTransition("PENDING", "PROCESSED")).isEqualTo(Status.PROCESSED);
    }

    @Test
    @DisplayName("AC-79 校验入库完成进入分析中，打标成功转已完成、失败转失败")
    void ac79_analyzingOutcomes() {
        assertThat(stateMachine.assertTransition("PROCESSED", "ANALYZING")).isEqualTo(Status.ANALYZING);
        assertThat(stateMachine.assertTransition("ANALYZING", "COMPLETED")).isEqualTo(Status.COMPLETED);
        assertThat(stateMachine.assertTransition("ANALYZING", "FAILED")).isEqualTo(Status.FAILED);
    }

    @Test
    @DisplayName("AC-79 AI 处理失败可重试：失败仅允许回到分析中")
    void ac79_failedRetry_onlyBackToAnalyzing() {
        assertThat(stateMachine.assertTransition("FAILED", "ANALYZING")).isEqualTo(Status.ANALYZING);
        assertThatThrownBy(() -> stateMachine.assertTransition("FAILED", "COMPLETED"))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> stateMachine.assertTransition("FAILED", "PENDING"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    @DisplayName("UH-02 解析失败/放弃匹配：待处理直接转失败终止，失败态不可被超时删除")
    void uh02_parseFailure_pendingToFailed() {
        assertThat(stateMachine.assertTransition("PENDING", "FAILED")).isEqualTo(Status.FAILED);
        assertThat(stateMachine.canDelete("FAILED")).isFalse();
    }

    @Test
    @DisplayName("AC-79 已完成为终态：不接受任何后续迁移")
    void ac79_completedIsTerminal() {
        for (Status target : Status.values()) {
            assertThatThrownBy(() -> stateMachine.assertTransition("COMPLETED", target.name()))
                    .isInstanceOf(ApiException.class);
        }
    }

    @ParameterizedTest
    @EnumSource(value = Status.class, names = "PENDING", mode = EnumSource.Mode.EXCLUDE)
    @DisplayName("UH-03 超时清理仅作用于待处理：已处理/分析中/已完成/失败不可删除")
    void uh03_timeoutCleanup_onlyPendingDeletable(Status status) {
        assertThat(stateMachine.canDelete(status.name())).isFalse();
    }

    @Test
    @DisplayName("UH-03 待处理超时无人确认可直接删除（删除即终态，不保留任务状态）")
    void uh03_pendingDeletable() {
        assertThat(stateMachine.canDelete("PENDING")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", " ", "UNKNOWN"})
    @DisplayName("REQ-06 未知或空任务状态显式拒绝（不静默按默认态处理）")
    void req06_unknownStatus_rejected(String code) {
        assertThatThrownBy(() -> stateMachine.assertTransition(code, "PROCESSED"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        assertThatThrownBy(() -> stateMachine.assertTransition("PENDING", code))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }
}
