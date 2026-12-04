package com.xjy.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.user.client.AiModelConfigClient;
import com.xjy.user.mapper.ApprovalMapper;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.Approval;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.OperationLog;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.ApprovalStatus;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 关键操作双人复核 Service 测试（T284）。
 * Implements: spec.md#REQ-74、AC-92；plan.md#1.4 AD-14、#2.5 关键操作复核。
 */
class ApprovalServiceTest {

    private static final long SUBMITTER = 1L;
    private static final long REVIEWER = 2L;

    private final ApprovalMapper approvalMapper = mock(ApprovalMapper.class);
    private final OperationLogMapper operationLogMapper = mock(OperationLogMapper.class);
    private final SysAccountMapper accountMapper = mock(SysAccountMapper.class);
    private final AccountService accountService = mock(AccountService.class);
    private final ParamConfigService paramConfigService = mock(ParamConfigService.class);
    private final AiModelConfigClient aiModelConfigClient = mock(AiModelConfigClient.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-27T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final ApprovalService approvalService = new ApprovalService(
            approvalMapper, operationLogMapper, accountMapper, accountService, paramConfigService,
            aiModelConfigClient, objectMapper, clock);

    @BeforeEach
    void stubWrites() {
        when(approvalMapper.insert(any(Approval.class))).thenAnswer(invocation -> {
            Approval saved = invocation.getArgument(0);
            saved.setApprovalId(10L);
            return 1;
        });
        when(approvalMapper.updateById(any(Approval.class))).thenReturn(1);
    }

    @Test
    @DisplayName("AC-92 提交复核：进入待复核状态且动作未生效")
    void ac92_submitReview_staysPendingWithoutEffect() {
        ApprovalSubmittedVO submitted = approvalService.submit(
                ApprovalOperationType.ACCOUNT_CREATE, accountCreatePayload(), SUBMITTER);

        assertThat(submitted.approvalId()).isEqualTo(10L);

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).insert(captor.capture());
        Approval saved = captor.getValue();
        assertThat(saved.getOperationType()).isEqualTo("ACCOUNT_CREATE");
        assertThat(saved.getStatus()).isEqualTo("PENDING");
        assertThat(saved.getSubmitterId()).isEqualTo(SUBMITTER);
        assertThat(saved.getCreatedAt()).isEqualTo(LocalDateTime.now(clock));
        verifyNoInteractions(accountService);
    }

    @Test
    @DisplayName("AC-92 密码重置提交复核：待复核期间账号密码未被修改")
    void ac92_passwordResetPending_noEffect() {
        approvalService.submit(ApprovalOperationType.PASSWORD_RESET,
                Map.of("accountId", 5L, "newPassword", "NewPassw0rd"), SUBMITTER);

        verifyNoInteractions(accountService);
    }

    @Test
    @DisplayName("AC-92 另一名系统管理员复核通过后动作生效并留痕")
    void ac92_approveByAnotherAdmin_appliesEffectAndAudits() {
        when(approvalMapper.selectById(10L)).thenReturn(pending(ApprovalOperationType.PASSWORD_RESET,
                SUBMITTER, Map.of("accountId", 5L, "newPassword", "NewPassw0rd")));

        approvalService.approve(10L, "同意", REVIEWER);

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).updateById(captor.capture());
        Approval reviewed = captor.getValue();
        assertThat(reviewed.getStatus()).isEqualTo("APPROVED");
        assertThat(reviewed.getReviewerId()).isEqualTo(REVIEWER);
        assertThat(reviewed.getReviewComment()).isEqualTo("同意");
        assertThat(reviewed.getReviewedAt()).isEqualTo(LocalDateTime.now(clock));

        verify(accountService).resetPassword(5L, "NewPassw0rd");
        verify(operationLogMapper).insert(any(OperationLog.class));
    }

    @Test
    @DisplayName("AC-92 复核人=提交人本人：拒绝复核")
    void ac92_reviewerEqualsSubmitter_forbidden() {
        when(approvalMapper.selectById(10L)).thenReturn(pending(ApprovalOperationType.PASSWORD_RESET,
                SUBMITTER, Map.of("accountId", 5L, "newPassword", "NewPassw0rd")));

        assertThatThrownBy(() -> approvalService.approve(10L, "同意", SUBMITTER))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
        verify(approvalMapper, never()).updateById(any(Approval.class));
        verifyNoInteractions(accountService);
    }

    @Test
    @DisplayName("AC-92 驳回：动作不生效且驳回留痕")
    void ac92_reject_noEffectAndAudits() {
        when(approvalMapper.selectById(10L)).thenReturn(pending(ApprovalOperationType.ACCOUNT_DISABLE,
                SUBMITTER, Map.of("accountId", 5L)));

        approvalService.reject(10L, "不允许停用", REVIEWER);

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("REJECTED");
        assertThat(captor.getValue().getReviewComment()).isEqualTo("不允许停用");
        verifyNoInteractions(accountService);
        verify(operationLogMapper).insert(any(OperationLog.class));
    }

    @Test
    @DisplayName("AC-92 状态机：已处理复核单不可重复复核（409）")
    void ac92_alreadyReviewed_conflict() {
        Approval reviewed = pending(ApprovalOperationType.PASSWORD_RESET,
                SUBMITTER, Map.of("accountId", 5L, "newPassword", "NewPassw0rd"));
        reviewed.setStatus(ApprovalStatus.APPROVED.name());
        when(approvalMapper.selectById(10L)).thenReturn(reviewed);

        assertThatThrownBy(() -> approvalService.approve(10L, "再次通过", REVIEWER))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
        verify(approvalMapper, never()).updateById(any(Approval.class));
    }

    @Test
    @DisplayName("复核单不存在：404 显式失败")
    void review_missingApproval_notFound() {
        when(approvalMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> approvalService.approve(99L, "同意", REVIEWER))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("备份恢复由运维执行：不在系统内提交复核")
    void submit_backupRestore_rejected() {
        assertThatThrownBy(() -> approvalService.submit(ApprovalOperationType.BACKUP_RESTORE,
                Map.of("target", "user_db"), SUBMITTER))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(approvalMapper, never()).insert(any(Approval.class));
    }

    @Test
    @DisplayName("生效失败：显式记录操作日志并告警，复核单保持已复核不回退")
    void approve_effectFails_explicitFailureWithoutRollback() {
        when(approvalMapper.selectById(10L)).thenReturn(pending(ApprovalOperationType.ACCOUNT_CREATE,
                SUBMITTER, accountCreatePayload()));
        when(accountService.create(any(AccountCreateCommand.class)))
                .thenThrow(new ApiException(ErrorCode.PARAM_INVALID, "登录账号已存在"));

        assertThatThrownBy(() -> approvalService.approve(10L, "同意", REVIEWER))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR);
                    assertThat(ex.getMessage()).contains("登录账号已存在");
                });

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("APPROVED");
        verify(operationLogMapper, times(2)).insert(any(OperationLog.class));
    }

    @ParameterizedTest
    @EnumSource(value = ApprovalOperationType.class,
            names = {"ACCOUNT_CREATE", "ACCOUNT_DISABLE", "PASSWORD_RESET", "ROLE_PERM_CHANGE"})
    @DisplayName("高危操作清单：复核通过后按类型编排生效")
    void approve_highRiskOperations_executeEffect(ApprovalOperationType type) {
        when(approvalMapper.selectById(10L)).thenReturn(pending(type, SUBMITTER, payloadOf(type)));

        approvalService.approve(10L, "同意", REVIEWER);

        switch (type) {
            case ACCOUNT_CREATE -> verify(accountService).create(any(AccountCreateCommand.class));
            case ACCOUNT_DISABLE -> verify(accountService).changeStatus(5L, "DISABLED");
            case PASSWORD_RESET -> verify(accountService).resetPassword(5L, "NewPassw0rd");
            case ROLE_PERM_CHANGE -> verify(accountService).update(eq(5L), any(AccountUpdateCommand.class));
            default -> throw new IllegalStateException("unexpected type: " + type);
        }
    }

    @Test
    @DisplayName("AC-92 参数配置复核通过：经 Nacos 发布参数变更")
    void ac92_paramConfigApproved_publishesToNacos() {
        Map<String, Object> payload = Map.of("key", "import.match.timeoutMinutes", "value", "45");
        when(approvalMapper.selectById(10L)).thenReturn(pending(
                ApprovalOperationType.PARAM_CONFIG, SUBMITTER, payload));

        approvalService.approve(10L, "同意", REVIEWER);

        verify(paramConfigService).publish(payload);
    }

    @Test
    @DisplayName("AC-92 参数发布失败：显式报错并告警，复核单保持已复核不回退")
    void ac92_paramPublishFailure_explicitWithoutRollback() {
        Map<String, Object> payload = Map.of("key", "import.match.timeoutMinutes", "value", "45");
        when(approvalMapper.selectById(10L)).thenReturn(pending(
                ApprovalOperationType.PARAM_CONFIG, SUBMITTER, payload));
        org.mockito.Mockito.doThrow(new IllegalStateException("参数发布失败：import.match.timeoutMinutes"))
                .when(paramConfigService).publish(payload);

        assertThatThrownBy(() -> approvalService.approve(10L, "同意", REVIEWER))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR);
                    assertThat(ex.getMessage()).contains("参数发布失败");
                });

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("APPROVED");
        verify(operationLogMapper, times(2)).insert(any(OperationLog.class));
    }

    @Test
    @DisplayName("AC-92 模型 Key 配置复核通过：由 user-service 编排调用 ai-service 应用配置")
    void ac92_modelKeyConfigApproved_appliesToAiService() {
        Map<String, Object> payload = Map.of("modelId", 7L,
                "config", Map.of("baseUrl", "https://api.example.com/v1"));
        when(approvalMapper.selectById(10L)).thenReturn(pending(
                ApprovalOperationType.MODEL_KEY_CONFIG, SUBMITTER, payload));

        approvalService.approve(10L, "同意", REVIEWER);

        verify(aiModelConfigClient).apply(eq(7L), any());
    }

    @Test
    @DisplayName("AC-92 模型配置应用失败：显式报错并告警，复核单保持已复核不回退")
    void ac92_modelApplyFailure_explicitWithoutRollback() {
        Map<String, Object> payload = Map.of("modelId", 7L);
        when(approvalMapper.selectById(10L)).thenReturn(pending(
                ApprovalOperationType.MODEL_KEY_CONFIG, SUBMITTER, payload));
        org.mockito.Mockito.doThrow(new IllegalStateException("模型配置应用失败：modelId=7"))
                .when(aiModelConfigClient).apply(eq(7L), any());

        assertThatThrownBy(() -> approvalService.approve(10L, "同意", REVIEWER))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.INTERNAL_ERROR);
                    assertThat(ex.getMessage()).contains("模型配置应用失败");
                });

        ArgumentCaptor<Approval> captor = ArgumentCaptor.forClass(Approval.class);
        verify(approvalMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("APPROVED");
        verify(operationLogMapper, times(2)).insert(any(OperationLog.class));
    }

    private Map<String, Object> payloadOf(ApprovalOperationType type) {
        return switch (type) {
            case ACCOUNT_CREATE -> accountCreatePayload();
            case ACCOUNT_DISABLE -> Map.of("accountId", 5L);
            case PASSWORD_RESET -> Map.of("accountId", 5L, "newPassword", "NewPassw0rd");
            case ROLE_PERM_CHANGE -> accountUpdatePayload();
            default -> Map.of();
        };
    }

    private Approval pending(ApprovalOperationType type, long submitterId, Map<String, Object> payload) {
        Approval approval = new Approval();
        approval.setApprovalId(10L);
        approval.setOperationType(type.name());
        try {
            approval.setPayload(objectMapper.writeValueAsString(payload));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
        approval.setSubmitterId(submitterId);
        approval.setStatus(ApprovalStatus.PENDING.name());
        approval.setCreatedAt(LocalDateTime.now(clock));
        return approval;
    }

    private static Map<String, Object> accountCreatePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("name", "张三");
        payload.put("accountName", "zhangsan");
        payload.put("password", "Passw0rd1");
        payload.put("employeeNo", "E001");
        payload.put("department", "信息中心");
        payload.put("city", "杭州");
        payload.put("roleCode", "TEACHER");
        payload.put("dataScope", "SCHOOL");
        payload.put("permissionNote", "仅课程查询");
        return payload;
    }

    private static Map<String, Object> accountUpdatePayload() {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("accountId", 5L);
        payload.put("name", "张三");
        payload.put("employeeNo", "E001");
        payload.put("department", "信息中心");
        payload.put("city", "杭州");
        payload.put("roleCode", "DATA_ANALYST");
        payload.put("dataScope", "ALL");
        payload.put("permissionNote", "数据分析");
        return payload;
    }
}
