package com.xjy.data.service;

import com.xjy.data.mapper.ImportTaskMapper;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

/**
 * 大文件分批编排：扫描待处理任务，抢占后调用流式分批处理器，落定 COMPLETED/FAILED。
 * 单任务失败只影响自身并显式记录诊断，不阻断其他任务。
 * Implements: spec.md#NFR-09、AC-87；plan.md#1.4 AD-10、#4.4 定时任务清单。
 */
@Service
public class LargeImportBatchService {

    static final String BATCH_COMPLETED = "COMPLETED";
    static final String BATCH_FAILED = "FAILED";
    private static final int SCAN_LIMIT = 10;
    private static final int MESSAGE_MAX_LENGTH = 500;
    private static final Logger log = LoggerFactory.getLogger(LargeImportBatchService.class);

    private final ImportTaskMapper importTaskMapper;
    private final ImportBatchProcessor importBatchProcessor;

    public LargeImportBatchService(ImportTaskMapper importTaskMapper,
                                   ImportBatchProcessor importBatchProcessor) {
        this.importTaskMapper = importTaskMapper;
        this.importBatchProcessor = importBatchProcessor;
    }

    /** 处理当前待编排/中断的任务，返回本次完成的任务数。 */
    public int processPending() {
        List<ImportTaskMapper.LargeFileTask> tasks =
                importTaskMapper.findPendingLargeTasks(SCAN_LIMIT);
        int completed = 0;
        for (ImportTaskMapper.LargeFileTask task : tasks) {
            if (importTaskMapper.claimLargeTask(task.id()) != 1) {
                continue;
            }
            try {
                Path file = Path.of(task.fileObjectKey());
                if (!Files.isRegularFile(file)) {
                    throw new ApiException(ErrorCode.NOT_FOUND,
                            "源文件不存在：" + task.fileObjectKey());
                }
                importBatchProcessor.process(task.id(), file, task.fileName());
                importTaskMapper.updateBatchStatus(task.id(), BATCH_COMPLETED, null);
                completed++;
                log.info("大文件分批处理完成 taskId={}, taskCode={}", task.id(), task.taskCode());
            } catch (RuntimeException ex) {
                String message = truncate(ex.getMessage() == null
                        ? ex.getClass().getSimpleName() : ex.getMessage());
                importTaskMapper.updateBatchStatus(task.id(), BATCH_FAILED, message);
                log.error("大文件分批处理失败 taskId={}, taskCode={}", task.id(), task.taskCode(), ex);
            }
        }
        return completed;
    }

    private static String truncate(String message) {
        return message.length() <= MESSAGE_MAX_LENGTH
                ? message : message.substring(0, MESSAGE_MAX_LENGTH);
    }
}
