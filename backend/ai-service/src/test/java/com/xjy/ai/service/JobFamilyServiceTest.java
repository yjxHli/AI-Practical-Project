package com.xjy.ai.service;

import com.xjy.ai.mq.TaggingModelClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.ObjectProvider;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 岗位族归类打标测试（T121）。
 * Implements: spec.md#REQ-11、AC-13、INV-02；db-design.md#CK-04 岗位族 4 类枚举。
 */
class JobFamilyServiceTest {

    private static final long MODEL_ID = 1L;
    private static final String JOB_NAME = "Java 开发工程师";
    private static final String JD = "负责后端服务开发，使用 AI 辅助编码。";

    private final TaggingModelClient modelClient = mock(TaggingModelClient.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<TaggingModelClient> modelClientProvider =
            mock(ObjectProvider.class);

    private JobFamilyService service;

    @BeforeEach
    void setUp() {
        when(modelClientProvider.getIfAvailable()).thenReturn(modelClient);
        service = new JobFamilyService(modelClientProvider);
    }

    @ParameterizedTest(name = "模型输出={0} → 岗位族={1}")
    @MethodSource("jobFamilyCases")
    @DisplayName("AC-13 AI 将岗位归入固定 4 类岗位族，归类打标自动生效")
    void ac13_classifyFixedFourFamilies(String modelOutput, String expected) {
        when(modelClient.classifyJobFamily(MODEL_ID, JOB_NAME, JD))
                .thenReturn(new TaggingModelClient.CallResult<>(modelOutput, 10L));

        TaggingModelClient.CallResult<String> result = service.classify(MODEL_ID, JOB_NAME, JD);

        assertThat(result.tokenUsage()).isEqualTo(10L);
        assertThat(result.value()).isEqualTo(expected);
    }

    @Test
    @DisplayName("AC-13 人工校正后以校正后的岗位族为准")
    void ac13_humanCorrectionOverridesAi() {
        assertThat(service.resolve("SOFTWARE_RD", "TEST_OPS")).isEqualTo("TEST_OPS");
        assertThat(service.resolve("SOFTWARE_RD", "数据与 AI")).isEqualTo("DATA_AI");
    }

    @Test
    @DisplayName("AC-13 无人工校正时沿用 AI 归类结果")
    void ac13_withoutCorrection_keepsAiResult() {
        assertThat(service.resolve("DATA_AI", null)).isEqualTo("DATA_AI");
        assertThat(service.resolve("DATA_AI", " ")).isEqualTo("DATA_AI");
    }

    @Test
    @DisplayName("AC-13 人工校正岗位族非法时显式失败，不静默沿用 AI 结果")
    void ac13_invalidCorrection_explicitFailure() {
        assertThatThrownBy(() -> service.resolve("SOFTWARE_RD", "PM"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("人工校正岗位族");
    }

    @Test
    @DisplayName("INV-02 仅固定 4 类岗位族计入有效职位")
    void inv02_onlyFourFamiliesCountAsValidPosition() {
        assertThat(service.countsAsValidPosition("SOFTWARE_RD")).isTrue();
        assertThat(service.countsAsValidPosition("DATA_AI")).isTrue();
        assertThat(service.countsAsValidPosition("TEST_OPS")).isTrue();
        assertThat(service.countsAsValidPosition("PRODUCT_DESIGN")).isTrue();
        assertThat(service.countsAsValidPosition(null)).isFalse();
        assertThat(service.countsAsValidPosition(" ")).isFalse();
        assertThat(service.countsAsValidPosition("产品运营")).isFalse();
    }

    @Test
    @DisplayName("REQ-11 模型返回空调用结果时显式失败，不产出岗位族标签")
    void req11_nullCallResult_explicitFailure() {
        when(modelClient.classifyJobFamily(MODEL_ID, JOB_NAME, JD)).thenReturn(null);

        assertThatThrownBy(() -> service.classify(MODEL_ID, JOB_NAME, JD))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("岗位族归类结果为空");
    }

    private static Stream<Arguments> jobFamilyCases() {
        return Stream.of(
                Arguments.of("SOFTWARE_RD", "SOFTWARE_RD"),
                Arguments.of("DATA_AI", "DATA_AI"),
                Arguments.of("TEST_OPS", "TEST_OPS"),
                Arguments.of("PRODUCT_DESIGN", "PRODUCT_DESIGN"),
                Arguments.of("软件研发", "SOFTWARE_RD"),
                Arguments.of("数据与 AI", "DATA_AI"),
                Arguments.of("测试运维", "TEST_OPS"),
                Arguments.of("产品设计", "PRODUCT_DESIGN"),
                Arguments.of("产品运营", null),
                Arguments.of("", null),
                Arguments.of(null, null));
    }
}
