package com.xjy.data.service;

import com.xjy.data.client.AiClient;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.EstimateRequest;
import com.xjy.data.model.EstimateVO;
import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T205：建议生成前预估服务测试（AC-24）。
 * 样本量按分析周期统计有效职位；建议范围校验；ai-service 不可用显式 503。
 * Implements: spec.md#REQ-19、AC-24；plan.md#3.2 `/api/v1/suggestions/pre-check`。
 */
@DisplayName("SuggestionPreCheckService 生成前预估（AC-24）")
class SuggestionPreCheckServiceTest {

    private final StatsMapper statsMapper = mock(StatsMapper.class);
    private final AiClient aiClient = mock(AiClient.class);
    private SuggestionPreCheckService service;

    @BeforeEach
    void setUp() {
        service = new SuggestionPreCheckService(statsMapper, aiClient);
    }

    @Test
    @DisplayName("AC-24 季度周期：样本量按季度有效职位统计，范围归一后调用 ai-service")
    void ac24_quarterlySampleAndEstimate() {
        when(statsMapper.countJobs(any())).thenReturn(120L);
        when(aiClient.estimate(any())).thenReturn(new EstimateVO(9, 18, 120));

        EstimateVO result = service.preCheck(new SuggestionGenCmd("2025-2026", "V1",
                "QUARTER", "2026Q3",
                List.of("DIRECTION", "COURSE_CONTENT", "SKILL_POINT"), "补充说明"));

        assertThat(result).isEqualTo(new EstimateVO(9, 18, 120));
        ArgumentCaptor<StatsCriteria> criteria = ArgumentCaptor.forClass(StatsCriteria.class);
        verify(statsMapper).countJobs(criteria.capture());
        assertThat(criteria.getValue().scope()).isEqualTo(Scope.EFFECTIVE_JOB);
        assertThat(criteria.getValue().start()).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(criteria.getValue().end()).isEqualTo(LocalDate.of(2026, 9, 30));
        assertThat(criteria.getValue().region()).isNull();
        assertThat(criteria.getValue().industry()).isNull();
        assertThat(criteria.getValue().jobFamily()).isNull();

        ArgumentCaptor<EstimateRequest> request = ArgumentCaptor.forClass(EstimateRequest.class);
        verify(aiClient).estimate(request.capture());
        assertThat(request.getValue().sampleSize()).isEqualTo(120L);
        assertThat(request.getValue().scopes())
                .containsExactly("DIRECTION", "COURSE_CONTENT", "SKILL_POINT");
    }

    @Test
    @DisplayName("AC-24 年度周期：时间范围为自然年；范围去重")
    void ac24_yearlySampleAndDistinctScopes() {
        when(statsMapper.countJobs(any())).thenReturn(80L);
        when(aiClient.estimate(any())).thenReturn(new EstimateVO(4, 8, 80));

        service.preCheck(new SuggestionGenCmd("2025-2026", "V1", "YEAR", "2025",
                List.of("direction", "DIRECTION"), null));

        ArgumentCaptor<StatsCriteria> criteria = ArgumentCaptor.forClass(StatsCriteria.class);
        verify(statsMapper).countJobs(criteria.capture());
        assertThat(criteria.getValue().start()).isEqualTo(LocalDate.of(2025, 1, 1));
        assertThat(criteria.getValue().end()).isEqualTo(LocalDate.of(2025, 12, 31));
        ArgumentCaptor<EstimateRequest> request = ArgumentCaptor.forClass(EstimateRequest.class);
        verify(aiClient).estimate(request.capture());
        assertThat(request.getValue().scopes()).containsExactly("DIRECTION");
    }

    @Test
    @DisplayName("AC-24 参数非法：缺学年/版本、空范围、非法周期均显式 400 且不调用 ai")
    void ac24_invalidCommandRejected() {
        assertInvalid(new SuggestionGenCmd("", "V1", "YEAR", "2025", List.of("DIRECTION"), null));
        assertInvalid(new SuggestionGenCmd("2025-2026", " ", "YEAR", "2025", List.of("DIRECTION"), null));
        assertInvalid(new SuggestionGenCmd("2025-2026", "V1", "YEAR", "2025", List.of(), null));
        assertInvalid(new SuggestionGenCmd("2025-2026", "V1", "MONTH", "2025-01", List.of("DIRECTION"), null));
        verify(aiClient, never()).estimate(any());
    }

    @Test
    @DisplayName("AC-24 ai-service 不可用：显式 503")
    void ac24_aiUnavailableIsServiceUnavailable() {
        when(statsMapper.countJobs(any())).thenReturn(10L);
        when(aiClient.estimate(any())).thenThrow(new IllegalStateException("connection refused"));

        assertThatThrownBy(() -> service.preCheck(new SuggestionGenCmd("2025-2026", "V1",
                "YEAR", "2025", List.of("DIRECTION"), null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
    }

    private void assertInvalid(SuggestionGenCmd command) {
        assertThatThrownBy(() -> service.preCheck(command))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
    }
}
