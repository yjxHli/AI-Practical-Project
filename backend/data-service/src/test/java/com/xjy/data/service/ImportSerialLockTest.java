package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T066：导入串行锁测试（同一时刻仅 1 个任务处理，第二个任务排队）。
 * Implements: spec.md#NFR-11、AC-88；plan.md#1.2 UH-16、#2.5 事务边界（Redis 导入串行锁）。
 */
@SuppressWarnings("unchecked")
class ImportSerialLockTest {

    private static final String LOCK_KEY = "import:serial:lock";

    private final Map<String, String> lockStore = new ConcurrentHashMap<>();
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ImportSerialExecutor executor;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.setIfAbsent(anyString(), anyString(), any(Duration.class)))
                .thenAnswer(invocation -> lockStore.putIfAbsent(
                        invocation.getArgument(0), invocation.getArgument(1)) == null);
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any()))
                .thenAnswer(invocation -> {
                    List<String> keys = invocation.getArgument(1);
                    String token = invocation.getArgument(2);
                    String key = keys.get(0);
                    if (token.equals(lockStore.get(key))) {
                        lockStore.remove(key);
                        return 1L;
                    }
                    return 0L;
                });
        executor = new ImportSerialExecutor(redisTemplate, new ImportProperties());
    }

    @Test
    @DisplayName("AC-88 已有任务处理中：第二个导入任务排队等待，同一时刻仅 1 个任务被处理")
    void ac88_secondTaskQueuedWhileFirstProcessing() throws Exception {
        CountDownLatch firstStarted = new CountDownLatch(1);
        CountDownLatch releaseFirst = new CountDownLatch(1);
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<ImportSerialExecutor.ExecutionResult<String>> first = pool.submit(() ->
                    executor.tryExecute("IMP-1", () -> {
                        maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
                        firstStarted.countDown();
                        awaitQuietly(releaseFirst);
                        running.decrementAndGet();
                        return "done-1";
                    }));
            assertThat(firstStarted.await(5, TimeUnit.SECONDS)).isTrue();

            ImportSerialExecutor.ExecutionResult<String> second =
                    executor.tryExecute("IMP-2", () -> "done-2");

            assertThat(second.executed()).isFalse();
            assertThat(second.result()).isNull();

            releaseFirst.countDown();
            ImportSerialExecutor.ExecutionResult<String> firstResult = first.get(5, TimeUnit.SECONDS);
            assertThat(firstResult.executed()).isTrue();
            assertThat(firstResult.result()).isEqualTo("done-1");
            assertThat(maxRunning.get()).isEqualTo(1);

            ImportSerialExecutor.ExecutionResult<String> retried =
                    executor.tryExecute("IMP-2", () -> "done-2");
            assertThat(retried.executed()).isTrue();
            assertThat(retried.result()).isEqualTo("done-2");
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("AC-88 并发发起两个导入任务：同一时刻仅 1 个任务被执行，另一个排队")
    void ac88_concurrentStarts_onlyOneTaskExecutes() throws Exception {
        CountDownLatch queuedSeen = new CountDownLatch(1);
        AtomicInteger running = new AtomicInteger();
        AtomicInteger maxRunning = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Callable<Boolean> attempt = () -> {
                boolean executed = executor.tryExecute("IMP", () -> {
                    maxRunning.accumulateAndGet(running.incrementAndGet(), Math::max);
                    awaitQuietly(queuedSeen);
                    running.decrementAndGet();
                    return "done";
                }).executed();
                if (!executed) {
                    queuedSeen.countDown();
                }
                return executed;
            };
            Future<Boolean> first = pool.submit(attempt);
            Future<Boolean> second = pool.submit(attempt);

            int executedCount = (first.get(5, TimeUnit.SECONDS) ? 1 : 0)
                    + (second.get(5, TimeUnit.SECONDS) ? 1 : 0);

            assertThat(executedCount).isEqualTo(1);
            assertThat(maxRunning.get()).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    @DisplayName("AC-88 串行锁按配置 TTL 持有，任务结束（含异常）即释放，可继续处理下一个任务")
    void ac88_lockReleasedOnCompletionOrFailure() {
        ImportProperties properties = new ImportProperties();
        properties.setSerialLockTtl(Duration.ofMinutes(5));
        executor = new ImportSerialExecutor(redisTemplate, properties);

        assertThatThrownBy(() -> executor.tryExecute("IMP-1", () -> {
            throw new IllegalStateException("批次处理失败");
        })).isInstanceOf(IllegalStateException.class).hasMessage("批次处理失败");

        verify(valueOperations).setIfAbsent(eq(LOCK_KEY), anyString(), eq(Duration.ofMinutes(5)));
        assertThat(lockStore).isEmpty();
        assertThat(executor.tryExecute("IMP-2", () -> "done-2").executed()).isTrue();
    }

    private static void awaitQuietly(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new IllegalStateException("等待超时");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待被中断", ex);
        }
    }
}
