package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * 导入任务串行执行器：Redis 串行锁保证同一时刻仅 1 个导入任务被处理，未取得锁的任务排队等待。
 * 排队任务保持"待处理"状态在任务列表可见（五态不新增"排队中"），由后续消费重试取得锁后处理。
 * Implements: spec.md#NFR-11、AC-88；plan.md#1.2 UH-16、#2.5 事务边界（Redis 导入串行锁，不做通用分布式锁框架）。
 */
@Service
public class ImportSerialExecutor {

    private static final Logger log = LoggerFactory.getLogger(ImportSerialExecutor.class);
    private static final String LOCK_KEY = "import:serial:lock";

    /** 仅释放自己持有的锁（TTL 过期后可能已被其他实例重新获取）。 */
    private static final DefaultRedisScript<Long> RELEASE_SCRIPT = new DefaultRedisScript<>(
            "if redis.call('get', KEYS[1]) == ARGV[1] then return redis.call('del', KEYS[1]) else return 0 end",
            Long.class);

    private final StringRedisTemplate redisTemplate;
    private final ImportProperties importProperties;

    public ImportSerialExecutor(StringRedisTemplate redisTemplate, ImportProperties importProperties) {
        this.redisTemplate = redisTemplate;
        this.importProperties = importProperties;
    }

    /**
     * 尝试取得导入串行锁并执行任务；未取得锁时不执行，返回 {@code executed=false}（排队）。
     * 任务异常显式抛出（不吞错），锁在 finally 中释放。
     */
    public <T> ExecutionResult<T> tryExecute(String taskCode, Supplier<T> task) {
        if (taskCode == null || taskCode.isBlank()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导入任务编码不能为空");
        }
        if (task == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "导入处理逻辑不能为空");
        }
        String token = UUID.randomUUID().toString();
        Boolean acquired = redisTemplate.opsForValue()
                .setIfAbsent(LOCK_KEY, token, importProperties.getSerialLockTtl());
        if (!Boolean.TRUE.equals(acquired)) {
            log.info("导入任务排队等待（串行锁占用中）：taskCode={}", taskCode);
            return new ExecutionResult<>(false, null);
        }
        log.info("导入串行锁已获取：taskCode={}", taskCode);
        try {
            return new ExecutionResult<>(true, task.get());
        } finally {
            release(token, taskCode);
        }
    }

    private void release(String token, String taskCode) {
        try {
            redisTemplate.execute(RELEASE_SCRIPT, List.of(LOCK_KEY), token);
            log.info("导入串行锁已释放：taskCode={}", taskCode);
        } catch (RuntimeException ex) {
            // 释放失败不掩盖任务处理结果；由锁 TTL 兜底并显式记录。
            log.error("导入串行锁释放失败，等待 TTL 过期：taskCode={}", taskCode, ex);
        }
    }

    /** 执行结果：executed=false 表示未取得锁、任务进入排队。 */
    public record ExecutionResult<T>(boolean executed, T result) {
    }
}
