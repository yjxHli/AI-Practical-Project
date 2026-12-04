package com.xjy.user.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.xjy.user.mapper.OperationLogMapper;
import com.xjy.user.model.OperationLog;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * 审计日志 90 天清理 Job（XXL-Job ②）：仅删除早于 90 天的记录，第 90 天内保留；删除量记日志。
 * Implements: spec.md#REQ-64、AC-66；plan.md#4.4 定时任务 ②。
 */
@Component
public class AuditCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(AuditCleanupJob.class);
    private static final int RETENTION_DAYS = 90;

    private final OperationLogMapper operationLogMapper;
    private final Clock clock;

    public AuditCleanupJob(OperationLogMapper operationLogMapper, Clock clock) {
        this.operationLogMapper = operationLogMapper;
        this.clock = clock;
    }

    @XxlJob("auditLogCleanupJob")
    public void auditLogCleanupJob() {
        cleanup();
    }

    /**
     * 执行清理并返回删除条数。
     */
    public int cleanup() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(RETENTION_DAYS);
        int deleted = operationLogMapper.delete(
                Wrappers.<OperationLog>query().lt("operate_time", cutoff));
        log.info("审计日志 90 天清理完成 cutoff={}, deleted={}", cutoff, deleted);
        return deleted;
    }
}
