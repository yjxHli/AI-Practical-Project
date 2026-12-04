package com.xjy.data.service;

import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.Set;

/**
 * 导入任务五态状态机：迁移守卫（合法迁移放行，非法迁移显式拒绝）、超时删除适用范围。
 * Implements: spec.md#REQ-06、AC-55、AC-79、UH-02；plan.md#2.2 导入任务状态机（v2.3 裁决）；db-design.md#CK-01。
 */
@Service
public class ImportTaskStateMachine {

    private static final Map<Status, Set<Status>> ALLOWED_TRANSITIONS = Map.of(
            Status.PENDING, Set.of(Status.PROCESSED, Status.FAILED),
            Status.PROCESSED, Set.of(Status.ANALYZING),
            Status.ANALYZING, Set.of(Status.COMPLETED, Status.FAILED),
            Status.FAILED, Set.of(Status.ANALYZING),
            Status.COMPLETED, Set.of());

    /**
     * 校验并返回目标状态；非法迁移显式抛 409（诊断包含迁移前后状态）。
     */
    public Status assertTransition(String from, String to) {
        Status fromStatus = parse(from);
        Status toStatus = parse(to);
        if (!ALLOWED_TRANSITIONS.get(fromStatus).contains(toStatus)) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "非法状态迁移：" + fromStatus.name() + "(" + fromStatus.getLabel() + ") → "
                            + toStatus.name() + "(" + toStatus.getLabel() + ")");
        }
        return toStatus;
    }

    /** 超时清理仅适用"待处理"（已处理后的任务数据已入库，不删除）。 */
    public boolean canDelete(String status) {
        return parse(status) == Status.PENDING;
    }

    public static Status parse(String status) {
        if (status == null || status.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "任务状态不能为空");
        }
        try {
            return Status.valueOf(status);
        } catch (IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "未知任务状态：" + status);
        }
    }

    /** 五态任务状态（CK-01：PENDING/PROCESSED/ANALYZING/COMPLETED/FAILED）。 */
    public enum Status {

        PENDING("待处理"),
        PROCESSED("已处理"),
        ANALYZING("分析中"),
        COMPLETED("已完成"),
        FAILED("失败");

        private final String label;

        Status(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }
}
