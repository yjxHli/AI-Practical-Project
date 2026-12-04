package com.xjy.data.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.TaskProgressVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T207：建议任务进度存储测试（NFR-04）。
 * 进度写 Redis（PENDING/RUNNING/COMPLETED/FAILED），读取缺失返回 null。
 * Implements: spec.md#REQ-19、NFR-04；plan.md#3.2 `/suggestions/tasks/{taskId}`。
 */
@DisplayName("SuggestionTaskStore 进度存储（NFR-04）")
class SuggestionTaskStoreTest {

    private final StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, String> valueOperations = mock(ValueOperations.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private SuggestionTaskStore store;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        store = new SuggestionTaskStore(redisTemplate, objectMapper, clock);
    }

    @Test
    @DisplayName("NFR-04 创建 PENDING 进度：写入 JSON 且 TTL 7 天")
    void nfr04_createPendingWritesJsonWithTtl() {
        store.createPending("SUG-1");

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq("suggestion:task:SUG-1"), json.capture(),
                eq(Duration.ofDays(7)));
        assertThat(json.getValue()).contains("\"status\":\"PENDING\"");
        assertThat(json.getValue()).contains("\"progressPercent\":0");
        assertThat(json.getValue()).contains("任务已提交");
    }

    @Test
    @DisplayName("NFR-04 读取进度：存在时解析，缺失返回 null")
    void nfr04_findParsesOrNull() throws Exception {
        TaskProgressVO saved = new TaskProgressVO("SUG-2", "COMPLETED", 100, "已完成",
                "2026-11-30T10:00:00");
        when(valueOperations.get("suggestion:task:SUG-2"))
                .thenReturn(objectMapper.writeValueAsString(saved));

        TaskProgressVO found = store.find("SUG-2");

        assertThat(found.status()).isEqualTo("COMPLETED");
        assertThat(found.progressPercent()).isEqualTo(100);
        assertThat(store.find("SUG-absent")).isNull();
    }

    @Test
    @DisplayName("NFR-04 更新进度：保留 createdAt 并覆盖状态")
    void nfr04_updateKeepsCreatedAt() throws Exception {
        TaskProgressVO pending = new TaskProgressVO("SUG-3", "PENDING", 0, "已提交",
                "2026-11-30T10:00:00");
        when(valueOperations.get("suggestion:task:SUG-3"))
                .thenReturn(objectMapper.writeValueAsString(pending));

        store.update("SUG-3", SuggestionTaskStore.STATUS_FAILED, 100, "分析失败：模型不可用");

        ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
        verify(valueOperations).set(eq("suggestion:task:SUG-3"), json.capture(),
                eq(Duration.ofDays(7)));
        assertThat(json.getValue()).contains("\"status\":\"FAILED\"");
        assertThat(json.getValue()).contains("2026-11-30T10:00:00");
    }
}
