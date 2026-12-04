package com.xjy.data.service;

import com.xjy.data.mapper.FieldRecognitionMapper;
import com.xjy.data.model.FieldRecognitionVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T094：字段识别说明统计测试（三识别率口径、高风险阈值、无数据显式 0.0）。
 * Implements: spec.md#REQ-71、AC-82、ASM-17。
 */
class FieldRecognitionServiceTest {

    private final FieldRecognitionMapper fieldRecognitionMapper = mock(FieldRecognitionMapper.class);
    private FieldRecognitionService service;

    @BeforeEach
    void setUp() {
        service = new FieldRecognitionService(fieldRecognitionMapper);
    }

    @Test
    @DisplayName("AC-82 三识别率按正式表全部记录为分母计算（保留 1 位小数）")
    void ac82_threeRecognitionRates() {
        stubCounts(10L, 10L, 6L, 9L);

        FieldRecognitionVO result = service.recognition();

        assertThat(result.jobNameRecognitionRate()).isEqualTo(100.0);
        assertThat(result.skillExtractionRate()).isEqualTo(60.0);
        assertThat(result.cityStandardizationRate()).isEqualTo(90.0);
    }

    @Test
    @DisplayName("AC-82 高风险字段显式提示人工确认：低于 90% 提示，达到阈值不提示")
    void ac82_highRiskFieldPrompt() {
        stubCounts(10L, 10L, 6L, 9L);

        FieldRecognitionVO result = service.recognition();

        assertThat(result.highRiskFields()).hasSize(1);
        assertThat(result.highRiskFields().get(0).fieldName()).isEqualTo("技能实体抽取");
        assertThat(result.highRiskFields().get(0).recognitionRate()).isEqualTo(60.0);
        assertThat(result.highRiskFields().get(0).advice()).contains("人工确认");
    }

    @Test
    @DisplayName("AC-82 无正式表数据：识别率显式 0.0 且三个字段均提示人工确认，不伪造成功率")
    void ac82_noData_explicitZeroAndPrompt() {
        stubCounts(0L, 0L, 0L, 0L);

        FieldRecognitionVO result = service.recognition();

        assertThat(result.jobNameRecognitionRate()).isEqualTo(0.0);
        assertThat(result.skillExtractionRate()).isEqualTo(0.0);
        assertThat(result.cityStandardizationRate()).isEqualTo(0.0);
        assertThat(result.highRiskFields()).extracting(FieldRecognitionVO.HighRiskField::fieldName)
                .containsExactly("岗位名称识别", "技能实体抽取", "城市标准化");
    }

    @Test
    @DisplayName("AC-82 三识别率均达标：高风险字段提示为空列表")
    void ac82_allRatesAboveThreshold_emptyPrompt() {
        stubCounts(10L, 10L, 10L, 10L);

        assertThat(service.recognition().highRiskFields()).isEmpty();
    }

    private void stubCounts(long total, long jobName, long skillExtracted, long cityStandardized) {
        when(fieldRecognitionMapper.countFormalRecords()).thenReturn(total);
        when(fieldRecognitionMapper.countJobNameRecognized()).thenReturn(jobName);
        when(fieldRecognitionMapper.countSkillExtracted()).thenReturn(skillExtracted);
        when(fieldRecognitionMapper.countCityStandardized()).thenReturn(cityStandardized);
    }
}
