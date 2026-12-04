package com.xjy.user.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.trace.TraceContext;
import com.xjy.user.client.AiModelConfigClient;
import com.xjy.user.mapper.ApprovalMapper;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.mapper.SysAccountMapper;
import com.xjy.user.model.AccountCreateCommand;
import com.xjy.user.model.AccountUpdateCommand;
import com.xjy.user.model.Approval;
import com.xjy.user.model.ApprovalSubmitCommand;
import com.xjy.user.model.ApprovalSubmittedVO;
import com.xjy.user.model.ApprovalVO;
import com.xjy.user.model.OperationLog;
import com.xjy.user.model.SysAccount;
import com.xjy.user.security.ApprovalOperationType;
import com.xjy.user.security.ApprovalStatus;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 关键操作双人复核：复核单状态机、复核权限与提交人互斥、通过后编排生效、通过/驳回留痕。
 * 复核单状态仅 PENDING→APPROVED/REJECTED；生效失败显式记录操作日志并告警，复核单保持 APPROVED 不回退。
 * Implements: spec.md#REQ-74、AC-92；plan.md#1.4 AD-14、#2.5 关键操作复核；db-design.md#TABLE-05A。
 */
@Service
public class ApprovalService {

    private static final Logger log = LoggerFactory.getLogger(ApprovalService.class);
    private static final String LOG_TYPE_OPERATION = "OPERATION";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final String APPROVALS_PATH = "/api/v1/admin/approvals";

    private final ApprovalMapper approvalMapper;
    private final OperationLogMapper operationLogMapper;
    private final SysAccountMapper accountMapper;
    private final AccountService accountService;
    private final ParamConfigService paramConfigService;
    private final AiModelConfigClient aiModelConfigClient;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public ApprovalService(ApprovalMapper approvalMapper, OperationLogMapper operationLogMapper,
                           SysAccountMapper accountMapper, AccountService accountService,
                           ParamConfigService paramConfigService,
                           AiModelConfigClient aiModelConfigClient,
                           ObjectMapper objectMapper, Clock clock) {
        this.approvalMapper = approvalMapper;
        this.operationLogMapper = operationLogMapper;
        this.accountMapper = accountMapper;
        this.accountService = accountService;
        this.paramConfigService = paramConfigService;
        this.aiModelConfigClient = aiModelConfigClient;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public Page<ApprovalVO> list(String status, long page, long size) {
        Page<Approval> result = approvalMapper.selectPage(new Page<>(page, size),
                Wrappers.<Approval>lambdaQuery()
                        .eq(status != null && !status.isBlank(), Approval::getStatus, status)
                        .orderByDesc(Approval::getCreatedAt));
        Page<ApprovalVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(result.getRecords().stream().map(ApprovalService::toVO).toList());
        return voPage;
    }

    public ApprovalSubmittedVO submit(ApprovalSubmitCommand command, long submitterId) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "复核单参数不能为空");
        }
        return submit(parseType(command.operationType()), command.payload(), submitterId);
    }

    public ApprovalSubmittedVO submit(ApprovalOperationType type, Map<String, Object> payload,
                                      long submitterId) {
        requireSubmittable(type);
        if (payload == null || payload.isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "复核参数快照不能为空");
        }
        Approval approval = new Approval();
        approval.setOperationType(type.name());
        approval.setPayload(writePayload(payload));
        approval.setSubmitterId(submitterId);
        approval.setStatus(ApprovalStatus.PENDING.name());
        approval.setCreatedAt(LocalDateTime.now(clock));
        approvalMapper.insert(approval);
        return new ApprovalSubmittedVO(approval.getApprovalId());
    }

    public void approve(long approvalId, String comment, long reviewerId) {
        Approval approval = requirePending(approvalId, reviewerId);
        approval.setStatus(ApprovalStatus.APPROVED.name());
        approval.setReviewerId(reviewerId);
        approval.setReviewComment(comment);
        approval.setReviewedAt(LocalDateTime.now(clock));
        approvalMapper.updateById(approval);

        ApprovalOperationType type = ApprovalOperationType.fromCode(approval.getOperationType());
        writeOperationLog(reviewerId, "关键操作复核通过：" + type.getLabel() + " #" + approvalId);
        try {
            applyEffect(type, readPayload(approval.getPayload()));
        } catch (RuntimeException ex) {
            writeOperationLog(reviewerId,
                    "关键操作复核已通过但生效失败：" + type.getLabel() + " #" + approvalId + "，" + ex.getMessage());
            log.error("关键操作复核生效失败 approvalId={}, type={}", approvalId, type.name(), ex);
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "复核已通过，但操作生效失败：" + ex.getMessage());
        }
    }

    public void reject(long approvalId, String comment, long reviewerId) {
        Approval approval = requirePending(approvalId, reviewerId);
        approval.setStatus(ApprovalStatus.REJECTED.name());
        approval.setReviewerId(reviewerId);
        approval.setReviewComment(comment);
        approval.setReviewedAt(LocalDateTime.now(clock));
        approvalMapper.updateById(approval);

        ApprovalOperationType type = ApprovalOperationType.fromCode(approval.getOperationType());
        writeOperationLog(reviewerId, "关键操作复核驳回：" + type.getLabel() + " #" + approvalId);
    }

    private Approval requirePending(long approvalId, long reviewerId) {
        Approval approval = approvalMapper.selectById(approvalId);
        if (approval == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "复核单不存在");
        }
        if (!ApprovalStatus.PENDING.name().equals(approval.getStatus())) {
            throw new ApiException(ErrorCode.CONFLICT, "复核单已处理，不能重复复核");
        }
        if (Objects.equals(approval.getSubmitterId(), reviewerId)) {
            throw new ApiException(ErrorCode.FORBIDDEN, "复核人不得为提交人本人");
        }
        return approval;
    }

    private void requireSubmittable(ApprovalOperationType type) {
        if (type == ApprovalOperationType.BACKUP_RESTORE) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "备份恢复由运维执行，不在系统内发起复核");
        }
    }

    /**
     * 通过后按操作类型编排生效动作；参数配置经 Nacos OpenAPI 发布，模型 Key 配置调用 ai-service 应用。
     */
    private void applyEffect(ApprovalOperationType type, Map<String, Object> payload) {
        switch (type) {
            case ACCOUNT_CREATE -> accountService.create(new AccountCreateCommand(
                    text(payload, "name"), text(payload, "accountName"), text(payload, "password"),
                    text(payload, "employeeNo"), text(payload, "department"), text(payload, "city"),
                    text(payload, "roleCode"), text(payload, "dataScope"),
                    text(payload, "permissionNote")));
            case ACCOUNT_DISABLE -> accountService.changeStatus(number(payload, "accountId"), STATUS_DISABLED);
            case PASSWORD_RESET -> accountService.resetPassword(number(payload, "accountId"),
                    text(payload, "newPassword"));
            case ROLE_PERM_CHANGE -> accountService.update(number(payload, "accountId"),
                    new AccountUpdateCommand(text(payload, "name"), text(payload, "employeeNo"),
                            text(payload, "department"), text(payload, "city"),
                            text(payload, "roleCode"), text(payload, "dataScope"),
                            text(payload, "permissionNote")));
            case PARAM_CONFIG -> paramConfigService.publish(payload);
            case MODEL_KEY_CONFIG -> aiModelConfigClient.apply(number(payload, "modelId"),
                    config(payload));
            default -> throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "该操作类型的生效编排尚未启用：" + type.getLabel());
        }
    }

    private void writeOperationLog(long operatorId, String content) {
        OperationLog entry = new OperationLog();
        entry.setLogType(LOG_TYPE_OPERATION);
        entry.setAccountId(operatorId);
        SysAccount operator = accountMapper.selectById(operatorId);
        if (operator != null) {
            entry.setAccountName(operator.getAccountName());
            entry.setEmployeeNo(operator.getEmployeeNo());
        }
        entry.setOperateTime(LocalDateTime.now(clock));
        entry.setOperateContent(content);
        entry.setRequestPath(APPROVALS_PATH);
        entry.setTraceId(TraceContext.currentTraceId());
        operationLogMapper.insert(entry);
    }

    private static ApprovalOperationType parseType(String code) {
        try {
            return ApprovalOperationType.fromCode(code);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "不支持的关键操作类型：" + code);
        }
    }

    private String writePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "复核参数快照序列化失败");
        }
    }

    private Map<String, Object> readPayload(String payload) {
        try {
            return objectMapper.readValue(payload, new TypeReference<>() {
            });
        } catch (Exception ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "复核参数快照解析失败");
        }
    }

    private static String text(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value == null ? null : String.valueOf(value);
    }

    private static Map<String, Object> config(Map<String, Object> payload) {
        Object value = payload.get("config");
        if (value == null) {
            return Map.of();
        }
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> config = new LinkedHashMap<>();
            map.forEach((key, item) -> config.put(String.valueOf(key), item));
            return config;
        }
        throw new ApiException(ErrorCode.PARAM_INVALID, "复核参数 config 必须为对象");
    }

    private static long number(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            try {
                return Long.parseLong(text.trim());
            } catch (NumberFormatException ignored) {
                // 落到下方统一报错
            }
        }
        throw new ApiException(ErrorCode.PARAM_INVALID, "复核参数缺少合法字段：" + key);
    }

    private static ApprovalVO toVO(Approval approval) {
        ApprovalOperationType type;
        try {
            type = ApprovalOperationType.fromCode(approval.getOperationType());
        } catch (IllegalArgumentException ex) {
            type = null;
        }
        String typeName = type == null ? approval.getOperationType() : type.getLabel();
        String statusName = switch (approval.getStatus()) {
            case "PENDING" -> ApprovalStatus.PENDING.getLabel();
            case "APPROVED" -> ApprovalStatus.APPROVED.getLabel();
            case "REJECTED" -> ApprovalStatus.REJECTED.getLabel();
            default -> approval.getStatus();
        };
        return new ApprovalVO(approval.getApprovalId(), approval.getOperationType(), typeName,
                approval.getPayload(), approval.getSubmitterId(), approval.getReviewerId(),
                approval.getStatus(), statusName, approval.getReviewComment(),
                approval.getCreatedAt(), approval.getReviewedAt());
    }
}
