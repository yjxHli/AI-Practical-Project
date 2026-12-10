package com.xjy.ai.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.RoutePolicyCommand;
import com.xjy.ai.model.RoutePolicyVO;
import com.xjy.mq.MessagePublisher;
import com.xjy.mq.MqTopic;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模型路由策略 Service 测试（T111）。
 * Implements: spec.md#REQ-68、AC-70、AC-92；plan.md#1.2 UH-11、#3.2 /api/v1/admin/models/route-policy；
 * db-design.md#TABLE-08 model_config（route_role / route_trigger_json / route_enabled）。
 */
class ModelRouteServiceTest {

    private static final long PRIMARY = 1L;
    private static final long BACKUP = 2L;

    private final ModelConfigMapper modelConfigMapper = mock(ModelConfigMapper.class);
    private final MessagePublisher messagePublisher = mock(MessagePublisher.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final ModelRuntimeRegistry runtimeRegistry = new ModelRuntimeRegistry();
    private final Clock clock =
            Clock.fixed(Instant.parse("2026-11-28T02:00:00Z"), ZoneId.of("Asia/Shanghai"));
    private final ModelRouteService service =
            new ModelRouteService(modelConfigMapper, messagePublisher, objectMapper, clock,
                    runtimeRegistry);

    @Test
    @DisplayName("AC-70 主模型连续失败达阈值：自动回落备用模型并在操作日志留痕")
    void ac70_primaryConsecutiveFailures_fallsBackToBackupAndAudits() {
        stubPolicy(3, 1000L, 100);

        service.recordResult(PRIMARY, false, 100);
        service.recordResult(PRIMARY, false, 100);
        assertThat(service.selectModel()).isEqualTo(PRIMARY);

        service.recordResult(PRIMARY, false, 100);

        assertThat(service.selectModel()).isEqualTo(BACKUP);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher).publish(eq(MqTopic.AUDIT_LOG), anyString(), payload.capture());
        assertThat(payload.getValue())
                .contains("自动回落").contains("备用模型").contains("MODEL_ROUTE");
    }

    @Test
    @DisplayName("AC-70 主模型恢复：自动切回主模型并留痕")
    void ac70_primaryRecovered_switchesBackAndAudits() {
        stubPolicy(1, 1000L, 100);

        service.recordResult(PRIMARY, false, 100);
        assertThat(service.selectModel()).isEqualTo(BACKUP);

        service.recordResult(PRIMARY, true, 50);

        assertThat(service.selectModel()).isEqualTo(PRIMARY);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(messagePublisher, times(2))
                .publish(eq(MqTopic.AUDIT_LOG), anyString(), payload.capture());
        assertThat(payload.getAllValues().get(1)).contains("自动切回").contains("已恢复");
    }

    @Test
    @DisplayName("REQ-68 超时计为失败：连续超时达阈值触发回落")
    void req68_timeoutCountsAsFailure() {
        stubPolicy(2, 1000L, 100);

        service.recordResult(PRIMARY, true, 100);
        assertThat(service.selectModel()).isEqualTo(PRIMARY);

        service.recordResult(PRIMARY, true, 1500);
        service.recordResult(PRIMARY, true, 1500);

        assertThat(service.selectModel()).isEqualTo(BACKUP);
    }

    @Test
    @DisplayName("AC-70 错误率达阈值：样本量达标后触发回落（边界：样本不足不触发）")
    void ac70_errorRateThreshold_fallsBack() {
        stubPolicy(99, 10000L, 50);

        service.recordResult(PRIMARY, false, 10);
        service.recordResult(PRIMARY, true, 10);
        service.recordResult(PRIMARY, false, 10);
        service.recordResult(PRIMARY, true, 10);
        assertThat(service.selectModel()).isEqualTo(PRIMARY);

        service.recordResult(PRIMARY, false, 10);

        assertThat(service.selectModel()).isEqualTo(BACKUP);
    }

    @Test
    @DisplayName("REQ-68 策略停用：主模型失败不回落、不留痕")
    void req68_policyDisabled_noFallback() {
        stubPolicy(1, 1000L, 100, false);

        service.recordResult(PRIMARY, false, 100);

        assertThat(service.selectModel()).isEqualTo(PRIMARY);
        verify(messagePublisher, never()).publish(any(), anyString(), anyString());
    }

    @Test
    @DisplayName("AC-70 备用模型未载入运行时：回落目标不可用时改选已载入的启用模型")
    void ac70_backupNotLoaded_prefersAvailableAppliedModel() {
        ModelConfig primary = routeModel(PRIMARY, "PRIMARY", 1, 1000L, 100, true);
        primary.setStatus("ENABLED");
        ModelConfig backup = routeModel(BACKUP, "BACKUP", 1, 1000L, 100, true);
        backup.setStatus("ENABLED");
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(primary, backup));
        runtimeRegistry.register(new com.xjy.ai.model.AppliedModelConfig(PRIMARY,
                "http://localhost:9999", "key", null, "LOCAL"));

        service.recordResult(PRIMARY, false, 100);

        assertThat(service.selectModel()).isEqualTo(PRIMARY);
    }

    @Test
    @DisplayName("REQ-68 路由触发条件 JSON 损坏：显式失败，不静默使用默认阈值")
    void req68_corruptedTriggerJson_explicitFailure() {
        ModelConfig primary = model(PRIMARY, "PRIMARY");
        primary.setRouteEnabled(1);
        primary.setRouteTriggerJson("not-json");
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(primary));

        assertThatThrownBy(service::selectModel)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("路由触发条件配置非法");
    }

    @Test
    @DisplayName("REQ-67 策略未启用：优先选用最新“已启用且已载入运行时”的模型")
    void req67_policyDisabled_prefersNewestEnabledAppliedModel() {
        ModelConfig primary = model(PRIMARY, "PRIMARY");
        primary.setStatus("ENABLED");
        ModelConfig newest = model(9L, null);
        newest.setStatus("ENABLED");
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(primary, newest));
        runtimeRegistry.register(new com.xjy.ai.model.AppliedModelConfig(PRIMARY,
                "http://localhost:9999", "key", null, "LOCAL"));
        runtimeRegistry.register(new com.xjy.ai.model.AppliedModelConfig(9L,
                "https://api.deepseek.com", "key-9", "deepseek-chat", "API"));

        assertThat(service.selectModel()).isEqualTo(9L);
    }

    @Test
    @DisplayName("AC-70 更新路由策略：主备角色与触发条件落库，当前生效模型为主模型")
    void ac70_updatePolicy_persistsRolesAndTrigger() {
        ModelConfig primary = model(PRIMARY, null);
        ModelConfig backup = model(BACKUP, null);
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(primary, backup));

        RoutePolicyVO policy = service.putPolicy(new RoutePolicyCommand(
                PRIMARY, BACKUP, 3, 3000L, 60, true));

        ArgumentCaptor<ModelConfig> captor = ArgumentCaptor.forClass(ModelConfig.class);
        verify(modelConfigMapper, times(2)).updateById(captor.capture());
        assertThat(captor.getAllValues())
                .anySatisfy(model -> {
                    assertThat(model.getModelId()).isEqualTo(PRIMARY);
                    assertThat(model.getRouteRole()).isEqualTo("PRIMARY");
                    assertThat(model.getRouteEnabled()).isEqualTo(1);
                    assertThat(model.getRouteTriggerJson())
                            .contains("\"consecutiveFailures\":3")
                            .contains("\"timeoutMillis\":3000")
                            .contains("\"errorRatePct\":60");
                })
                .anySatisfy(model -> {
                    assertThat(model.getModelId()).isEqualTo(BACKUP);
                    assertThat(model.getRouteRole()).isEqualTo("BACKUP");
                });
        assertThat(policy.primaryModelId()).isEqualTo(PRIMARY);
        assertThat(policy.backupModelId()).isEqualTo(BACKUP);
        assertThat(policy.activeModelId()).isEqualTo(PRIMARY);
        assertThat(service.selectModel()).isEqualTo(PRIMARY);
    }

    @ParameterizedTest(name = "非法路由策略：{0}")
    @MethodSource("invalidPolicies")
    @DisplayName("REQ-68 路由策略校验：主备相同/阈值非法/策略为空显式 400")
    void req68_updatePolicyRejectsInvalid(String reason, RoutePolicyCommand command) {
        assertThatThrownBy(() -> service.putPolicy(command))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(modelConfigMapper, never()).updateById(any(ModelConfig.class));
    }

    @Test
    @DisplayName("REQ-68 路由策略引用不存在的模型：显式 404")
    void req68_updatePolicyUnknownModel_notFound() {
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(model(PRIMARY, null)));

        assertThatThrownBy(() -> service.putPolicy(new RoutePolicyCommand(
                PRIMARY, 99L, 3, 3000L, 60, true)))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    private static Stream<Arguments> invalidPolicies() {
        return Stream.of(
                Arguments.of("策略为空", (RoutePolicyCommand) null),
                Arguments.of("主备相同", new RoutePolicyCommand(PRIMARY, PRIMARY, 3, 3000L, 60, true)),
                Arguments.of("连续失败次数为 0", new RoutePolicyCommand(PRIMARY, BACKUP, 0, 3000L, 60, true)),
                Arguments.of("超时阈值为 0", new RoutePolicyCommand(PRIMARY, BACKUP, 3, 0L, 60, true)),
                Arguments.of("错误率超界", new RoutePolicyCommand(PRIMARY, BACKUP, 3, 3000L, 101, true)),
                Arguments.of("错误率为负", new RoutePolicyCommand(PRIMARY, BACKUP, 3, 3000L, -1, true)));
    }

    private void stubPolicy(int consecutiveFailures, long timeoutMillis, int errorRatePct) {
        stubPolicy(consecutiveFailures, timeoutMillis, errorRatePct, true);
    }

    private void stubPolicy(int consecutiveFailures, long timeoutMillis, int errorRatePct,
                            boolean enabled) {
        when(modelConfigMapper.selectList(any())).thenReturn(
                List.of(routeModel(PRIMARY, "PRIMARY", consecutiveFailures, timeoutMillis,
                                errorRatePct, enabled),
                        routeModel(BACKUP, "BACKUP", consecutiveFailures, timeoutMillis,
                                errorRatePct, enabled)));
    }

    private ModelConfig model(long id, String role) {
        ModelConfig model = new ModelConfig();
        model.setModelId(id);
        model.setModelName("model-" + id);
        model.setRouteRole(role);
        model.setRouteEnabled(0);
        return model;
    }

    private ModelConfig routeModel(long id, String role, int consecutiveFailures,
                                   long timeoutMillis, int errorRatePct, boolean enabled) {
        ModelConfig model = model(id, role);
        model.setRouteEnabled(enabled ? 1 : 0);
        model.setRouteTriggerJson("{\"consecutiveFailures\":" + consecutiveFailures
                + ",\"timeoutMillis\":" + timeoutMillis
                + ",\"errorRatePct\":" + errorRatePct + "}");
        return model;
    }
}
