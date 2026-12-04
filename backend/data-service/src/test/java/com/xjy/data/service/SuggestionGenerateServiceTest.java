package com.xjy.data.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.model.SuggestionGenCmd;
import com.xjy.data.model.SuggestionTaskAcceptedVO;
import com.xjy.data.model.TaskProgressVO;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T207：建议生成任务链测试（AC-24/AC-25/UH-12）。
 * 手动触发参数校验、无数据显式提示、suggestion-task 投递、进度查询完成/失败显式。
 * Implements: spec.md#REQ-19、REQ-20、AC-24、AC-25；plan.md#3.2 `/suggestions/generate`、`/tasks/{taskId}`。
 */
@DisplayName("SuggestionGenerateService 建议生成任务链（AC-24/AC-25）")
class SuggestionGenerateServiceTest {

    private final StatsMapper statsMapper = mock(StatsMapper.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final SuggestionTaskStore taskStore = mock(SuggestionTaskStore.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private SuggestionGenerateService service;

    private static final SuggestionGenCmd COMMAND = new SuggestionGenCmd("2025-2026", "V1",
            "QUARTER", "2026Q3",
            List.of("DIRECTION", "COURSE_CONTENT", "SKILL_POINT"), "补充说明");

    @BeforeEach
    void setUp() {
        service = new SuggestionGenerateService(statsMapper, messagePublisher, taskStore,
                objectMapper);
    }

    @Test
    @DisplayName("AC-24 生成任务：写 PENDING 进度并投递 suggestion-task（payload 含命令与样本量）")
    void ac24_generatePublishesTaskAndCreatesProgress() throws Exception {
        when(statsMapper.countJobs(any())).thenReturn(120L);

        SuggestionTaskAcceptedVO accepted = service.generate(COMMAND);

        assertThat(accepted.taskId()).startsWith("SUG-");
        verify(taskStore).createPending(accepted.taskId());
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.SUGGESTION_TASK), eq(accepted.taskId()),
                payload.capture());
        JsonNode message = objectMapper.readTree(payload.getValue());
        assertThat(message.get("taskId").asText()).isEqualTo(accepted.taskId());
        assertThat(message.get("academicYear").asText()).isEqualTo("2025-2026");
        assertThat(message.get("versionNo").asText()).isEqualTo("V1");
        assertThat(message.get("periodType").asText()).isEqualTo("QUARTER");
        assertThat(message.get("periodValue").asText()).isEqualTo("2026Q3");
        assertThat(message.get("sampleSize").asLong()).isEqualTo(120L);
        assertThat(message.get("scopes")).extracting(JsonNode::asText)
                .containsExactly("DIRECTION", "COURSE_CONTENT", "SKILL_POINT");
        assertThat(message.get("remark").asText()).isEqualTo("补充说明");
    }

    @Test
    @DisplayName("UH-12 所选范围无岗位数据：显式 400“无可分析数据”，不投递不建进度")
    void uh12_noDataFailsExplicitly() {
        when(statsMapper.countJobs(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.generate(COMMAND))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("无可分析数据")
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.PARAM_INVALID);
        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
        verify(taskStore, never()).createPending(anyString());
    }

    @Test
    @DisplayName("AC-24 参数非法：缺学年/版本、空范围显式 400")
    void ac24_invalidCommandRejected() {
        assertThatThrownBy(() -> service.generate(new SuggestionGenCmd("", "V1", "YEAR",
                "2025", List.of("DIRECTION"), null)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.generate(new SuggestionGenCmd("2025-2026", "V1",
                "YEAR", "2025", List.of(), null)))
                .isInstanceOf(ApiException.class);
        verify(statsMapper, never()).countJobs(any());
    }

    @Test
    @DisplayName("AC-24 MQ 投递失败：显式 503 并清理已建进度键")
    void ac24_publishFailureIsServiceUnavailable() {
        when(statsMapper.countJobs(any())).thenReturn(10L);
        doThrow(new IllegalStateException("mq down")).when(messagePublisher)
                .publish(eq(MqTopic.SUGGESTION_TASK), anyString(), anyString());

        assertThatThrownBy(() -> service.generate(COMMAND))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE);
        ArgumentCaptor<String> taskId = ArgumentCaptor.forClass(String.class);
        verify(taskStore).createPending(taskId.capture());
        verify(taskStore).delete(taskId.getValue());
    }

    @Test
    @DisplayName("NFR-04 进度查询：返回状态/进度/文案；任务不存在显式 404")
    void nfr04_progressReturnsExplicitState() {
        when(taskStore.find("SUG-1")).thenReturn(new TaskProgressVO("SUG-1",
                SuggestionTaskStore.STATUS_RUNNING, 40, "分析中", "2026-11-30T10:00:00"));

        TaskProgressVO progress = service.progress("SUG-1");

        assertThat(progress.status()).isEqualTo("RUNNING");
        assertThat(progress.progressPercent()).isEqualTo(40);

        when(taskStore.find("SUG-missing")).thenReturn(null);
        assertThatThrownBy(() -> service.progress("SUG-missing"))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}
