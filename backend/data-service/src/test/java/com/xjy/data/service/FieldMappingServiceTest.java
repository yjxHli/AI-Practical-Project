package com.xjy.data.service;

import com.xjy.data.config.ImportProperties;
import com.xjy.data.model.MappingRuleVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T072：字段映射缓存优先 Service 表格驱动测试（缓存命中复用、未命中才 AI、UH-04 人工兜底、R-03 缓存风险）。
 * Implements: spec.md#REQ-04、AC-04、AC-77；plan.md#5.2 ⑤ 字段映射缓存优先（REQ-04/AC-77）。
 */
@SuppressWarnings("unchecked")
class FieldMappingServiceTest {

    private static final List<String> HEADERS = List.of("岗位名称", "工作地点", "行业");
    private static final Map<String, String> CACHED_TARGETS = Map.of(
            "岗位名称", "jobName",
            "工作地点", "workLocation",
            "行业", "industry");

    private final Map<String, String> cache = new ConcurrentHashMap<>();
    private StringRedisTemplate redisTemplate;
    private ValueOperations<String, String> valueOperations;
    private ImportProperties properties;
    private final AtomicInteger aiInvocations = new AtomicInteger();
    private List<String> aiHeaders = List.of();
    private boolean aiSucceeds = true;

    @BeforeEach
    void setUp() {
        redisTemplate = mock(StringRedisTemplate.class);
        valueOperations = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.get(anyString())).thenAnswer(invocation -> cache.get(invocation.getArgument(0)));
        properties = new ImportProperties();
    }

    static Stream<Arguments> cachePriorityMatrix() {
        return Stream.of(
                Arguments.of(2, 0),
                Arguments.of(3, 0),
                Arguments.of(0, 1));
    }

    @ParameterizedTest(name = "[{index}] 缓存字段={0} 个，AI 预映射={1} 个")
    @MethodSource("cachePriorityMatrix")
    @DisplayName("AC-77 缓存优先：缓存字段直接复用（source=CACHE），仅未缓存字段走 AI 预映射（source=AI 带置信度）")
    void ac77_cacheFirst_onlyUncachedFieldsRemappedByAi(int cachedCount, int expectedAiCount) {
        for (int index = 0; index < cachedCount; index++) {
            String header = HEADERS.get(index);
            cache.put(cacheKey(header), CACHED_TARGETS.get(header));
        }
        FieldMappingService service = newService();

        FieldMappingService.PreMappingResult result = service.premap(HEADERS, List.of("Java开发", "南京", ""));

        assertThat(result.rules()).hasSize(HEADERS.size());
        assertThat(countBySource(result.rules(), "CACHE")).isEqualTo(cachedCount);
        assertThat(countBySource(result.rules(), "AI")).isEqualTo(expectedAiCount);
        assertThat(aiInvocations.get()).isEqualTo(expectedAiCount == 0 ? 0 : 1);
        assertThat(aiHeaders).hasSize(expectedAiCount);
        result.rules().stream()
                .filter(rule -> "CACHE".equals(rule.source()))
                .forEach(rule -> {
                    assertThat(rule.targetField()).isEqualTo(CACHED_TARGETS.get(rule.sourceCol()));
                    assertThat(rule.confidence()).isEqualTo(100);
                    assertThat(rule.needConfirm()).isFalse();
                });
        result.rules().stream()
                .filter(rule -> "AI".equals(rule.source()))
                .forEach(rule -> {
                    assertThat(rule.confidence()).isEqualTo(86);
                    assertThat(rule.needConfirm()).isFalse();
                });
        assertThat(result.needConfirm()).isFalse();
        assertThat(result.errorMessage()).isNull();
    }

    @Test
    @DisplayName("UH-04 AI 预映射失败：未缓存字段转人工全量映射并显式暴露诊断（缓存字段仍复用）")
    void uh04_aiFailure_manualFallbackExplicit() {
        cache.put(cacheKey("岗位名称"), "jobName");
        cache.put(cacheKey("工作地点"), "workLocation");
        aiSucceeds = false;
        FieldMappingService service = newService();

        FieldMappingService.PreMappingResult result = service.premap(
                List.of("岗位名称", "工作地点", "未知列"), List.of("Java开发", "南京", ""));

        assertThat(aiInvocations.get()).isEqualTo(1);
        assertThat(aiHeaders).containsExactly("未知列");
        assertThat(countBySource(result.rules(), "CACHE")).isEqualTo(2);
        assertThat(countBySource(result.rules(), "MANUAL")).isEqualTo(1);
        MappingRuleVO manual = result.rules().stream()
                .filter(rule -> "MANUAL".equals(rule.source())).findFirst().orElseThrow();
        assertThat(manual.sourceCol()).isEqualTo("未知列");
        assertThat(manual.targetField()).isNull();
        assertThat(manual.needConfirm()).isTrue();
        assertThat(result.needConfirm()).isTrue();
        assertThat(result.errorMessage()).contains("AI 预映射失败").contains("ai-service 不可用");
    }

    @Test
    @DisplayName("R-03 缓存映射仅作为可确认建议返回，预映射不写缓存、不自动确认")
    void r03_cachedMapping_returnedAsSuggestionWithoutWrite() {
        cache.put(cacheKey("岗位名称"), "jobName");
        FieldMappingService service = newService();

        FieldMappingService.PreMappingResult result = service.premap(List.of("岗位名称"), List.of("Java开发"));

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.source()).isEqualTo("CACHE");
            assertThat(rule.sourceCol()).isEqualTo("岗位名称");
            assertThat(rule.targetField()).isEqualTo("jobName");
        });
        verify(valueOperations, never()).set(anyString(), anyString());
        verify(valueOperations, never()).set(anyString(), anyString(), any(Duration.class));
    }

    @Test
    @DisplayName("AC-77 映射确认后写缓存使用配置 TTL（缓存读写均走 Redis 且有过期策略）")
    void ac77_cacheWrite_usesConfiguredTtl() {
        properties.setMappingCacheTtl(Duration.ofDays(7));
        FieldMappingService service = newService();

        service.cacheMapping(" 岗位名称 ", "jobName");

        verify(valueOperations).set(eq("import:mapping:岗位名称"), eq("jobName"), eq(Duration.ofDays(7)));
    }

    @ParameterizedTest(name = "[{index}] {0} → {1}")
    @MethodSource("aliasMappingMatrix")
    @DisplayName("AC-77 T311 A~G 别名表复用：岗位/待遇/发布时间/所在城市等直接已映射（置信度 100，无需人工确认）")
    void t311_aliasHeaders_preMappedWithoutConfirm(String header, String targetField) {
        FieldMappingService service = newService();

        FieldMappingService.PreMappingResult result = service.premap(List.of(header), List.of("示例"));

        assertThat(result.rules()).singleElement().satisfies(rule -> {
            assertThat(rule.targetField()).isEqualTo(targetField);
            assertThat(rule.confidence()).isEqualTo(100);
            assertThat(rule.source()).isEqualTo("ALIAS");
            assertThat(rule.needConfirm()).isFalse();
        });
        assertThat(result.needConfirm()).isFalse();
        assertThat(aiInvocations.get()).isZero();
    }

    static Stream<Arguments> aliasMappingMatrix() {
        return Stream.of(
                Arguments.of("岗位", "jobName"),
                Arguments.of("待遇", "salary"),
                Arguments.of("发布时间", "publishDate"),
                Arguments.of("所在城市", "workLocation"),
                Arguments.of("岗位职责", "jd"),
                Arguments.of("联系人", "contactName"));
    }

    @Test
    @DisplayName("AC-77 T311 未知表头仍走 AI/人工确认，不被别名误判")
    void t311_unknownHeader_stillNeedsAiOrManual() {
        FieldMappingService service = newService();

        FieldMappingService.PreMappingResult result = service.premap(List.of("未知列"), List.of("值"));

        assertThat(aiInvocations.get()).isEqualTo(1);
        assertThat(aiHeaders).containsExactly("未知列");
        assertThat(countBySource(result.rules(), "ALIAS")).isZero();
    }

    private FieldMappingService newService() {
        FieldMappingService.MappingSuggestionClient client = (headers, firstRow) -> {
            aiInvocations.incrementAndGet();
            aiHeaders = new ArrayList<>(headers);
            if (!aiSucceeds) {
                throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, "ai-service 不可用");
            }
            return headers.stream()
                    .map(header -> new MappingRuleVO(
                            header, "industry".equals(header) ? "industry" : "unknown", 86, "AI", "建议映射", false))
                    .toList();
        };
        return new FieldMappingService(redisTemplate, properties, client);
    }

    private static String cacheKey(String header) {
        return "import:mapping:" + header;
    }

    private static long countBySource(List<MappingRuleVO> rules, String source) {
        return rules.stream().filter(rule -> source.equals(rule.source())).count();
    }
}
