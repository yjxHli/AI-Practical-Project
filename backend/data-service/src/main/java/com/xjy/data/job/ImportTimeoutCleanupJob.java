package com.xjy.data.job;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.data.service.ImportTaskStateMachine;
import com.xjy.storage.FileStorageClient;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 导入"待处理"超时清理 Job（XXL-Job ①）：超过配置时限（默认 30 分钟）无人确认则删除临时任务与本地磁盘临时文件；
 * 已处理后任务不受影响（仅 PENDING 可删），删除逐条留日志。
 * Implements: spec.md#REQ-04、OPEN-05（30 分钟）；plan.md#1.2 UH-03、#4.4 定时任务 ①。
 */
@Component
public class ImportTimeoutCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(ImportTimeoutCleanupJob.class);

    private final ImportTaskMapper importTaskMapper;
    private final FileStorageClient fileStorageClient;
    private final ImportProperties importProperties;
    private final Clock clock;

    public ImportTimeoutCleanupJob(ImportTaskMapper importTaskMapper, FileStorageClient fileStorageClient,
                                   ImportProperties importProperties, Clock clock) {
        this.importTaskMapper = importTaskMapper;
        this.fileStorageClient = fileStorageClient;
        this.importProperties = importProperties;
        this.clock = clock;
    }

    @XxlJob("importTimeoutCleanupJob")
    @Transactional
    public void importTimeoutCleanupJob() {
        int removed = cleanup();
        log.info("导入待处理超时清理完成：removed={}", removed);
    }

    /**
     * 执行清理并返回删除任务数（"超过"时限才删除：恰好等于时限保留）。
     */
    int cleanup() {
        LocalDateTime now = LocalDateTime.now(clock);
        Duration timeout = importProperties.getPendingTimeout();
        List<ImportTaskMapper.PendingTask> tasks = importTaskMapper.findPendingTasks();
        int removed = 0;
        for (ImportTaskMapper.PendingTask task : tasks) {
            if (!ImportTaskStateMachine.Status.PENDING.name().equals(task.status())) {
                continue;
            }
            if (Duration.between(task.createdAt(), now).compareTo(timeout) <= 0) {
                continue;
            }
            if (task.fileObjectKey() != null && !task.fileObjectKey().isBlank()) {
                fileStorageClient.deleteFile(Path.of(task.fileObjectKey()));
            }
            importTaskMapper.deleteTempRecords(task.id());
            importTaskMapper.deleteTask(task.id());
            log.info("待处理导入任务超时删除：taskCode={}, createdAt={}, file={}",
                    task.taskCode(), task.createdAt(), task.fileObjectKey());
            removed++;
        }
        return removed;
    }
}
