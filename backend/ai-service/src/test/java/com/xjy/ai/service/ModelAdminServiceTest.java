package com.xjy.ai.service;

import com.xjy.ai.mapper.ModelConfigMapper;
import com.xjy.ai.mapper.ModelQuotaMapper;
import com.xjy.ai.model.AppliedModelConfig;
import com.xjy.ai.model.ApplyModelConfigCommand;
import com.xjy.ai.model.ModelCommand;
import com.xjy.ai.model.ModelConfig;
import com.xjy.ai.model.ModelVO;
import com.xjy.ai.security.ApiKeyCipher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;

import java.lang.reflect.RecordComponent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 模型接入管理 Service 测试（T109）。
 * Implements: spec.md#REQ-67、AC-69、REQ-74、AC-92；plan.md#3.2 /api/v1/admin/models、
 * /internal/ai/model-config/apply；db-design.md#TABLE-08 model_config。
 */
class ModelAdminServiceTest {

    private static final String PLAIN_KEY = "sk-live-abc123";
    private static final String SECRET = "unit-test-model-key-secret";

    private final ModelConfigMapper modelConfigMapper = mock(ModelConfigMapper.class);
    private final ModelQuotaMapper modelQuotaMapper = mock(ModelQuotaMapper.class);
    private final ModelRouteService modelRouteService = mock(ModelRouteService.class);
    private final ApiKeyCipher apiKeyCipher = new ApiKeyCipher(SECRET);
    private final ModelRuntimeRegistry runtimeRegistry = new ModelRuntimeRegistry();
    private final ModelAdminService service = new ModelAdminService(modelConfigMapper, apiKeyCipher,
            runtimeRegistry, modelQuotaMapper, modelRouteService);

    @BeforeEach
    void stubInsert() {
        when(modelConfigMapper.insert(any(ModelConfig.class))).thenAnswer(invocation -> {
            ModelConfig saved = invocation.getArgument(0);
            saved.setModelId(1L);
            return 1;
        });
        when(modelConfigMapper.updateById(any(ModelConfig.class))).thenReturn(1);
        when(modelConfigMapper.deleteById(1L)).thenReturn(1);
    }

    @Test
    @DisplayName("AC-69 新增模型：API Key 以 AES 密文存储，保存后进入灰度验证，回显不含 Key")
    void ac69_createEncryptsKeyAndEntersGreyVerification() {
        ModelVO vo = service.create(validCommand());

        ArgumentCaptor<ModelConfig> captor = ArgumentCaptor.forClass(ModelConfig.class);
        verify(modelConfigMapper).insert(captor.capture());
        ModelConfig saved = captor.getValue();
        assertThat(saved.getApiKeyCipher()).isNotEqualTo(PLAIN_KEY);
        assertThat(apiKeyCipher.decrypt(saved.getApiKeyCipher())).isEqualTo(PLAIN_KEY);
        assertThat(saved.getStatus()).isEqualTo("GREY");
        assertThat(vo.status()).isEqualTo("GREY");
        assertThat(vo.statusLabel()).isEqualTo("灰度验证");
        assertThat(vo.modelId()).isEqualTo(1L);
    }

    @Test
    @DisplayName("AC-69 模型回显结构不含 API Key 字段（保存后不可再查看）")
    void ac69_modelVONeverExposesApiKey() {
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(
                model(1L, "GREY"), model(2L, "ENABLED")));

        List<ModelVO> models = service.list();

        assertThat(models).hasSize(2);
        assertThat(Arrays.stream(ModelVO.class.getRecordComponents())
                .map(RecordComponent::getName))
                .doesNotContain("apiKey", "apiKeyCipher");
    }

    @ParameterizedTest(name = "非法新增参数：{0}")
    @MethodSource("invalidCommands")
    @DisplayName("REQ-67 新增模型必填校验：名称/服务商/接入方式/BaseURL/API Key 缺失显式 400")
    void req67_createRejectsInvalidCommand(String reason, ModelCommand command) {
        assertThatThrownBy(() -> service.create(command))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verify(modelConfigMapper, never()).insert(any(ModelConfig.class));
    }

    @Test
    @DisplayName("REQ-67 修改模型：API Key 留空不覆盖原密文")
    void req67_updateWithBlankKeyKeepsCipher() {
        ModelConfig existing = model(1L, "GREY");
        existing.setApiKeyCipher(apiKeyCipher.encrypt("old-key"));
        when(modelConfigMapper.selectById(1L)).thenReturn(existing);

        ModelVO vo = service.update(1L, new ModelCommand("GPT-4o", "OpenAI", "API",
                "https://api.openai.com/v1", "  ", "更新备注"));

        ArgumentCaptor<ModelConfig> captor = ArgumentCaptor.forClass(ModelConfig.class);
        verify(modelConfigMapper).updateById(captor.capture());
        assertThat(apiKeyCipher.decrypt(captor.getValue().getApiKeyCipher())).isEqualTo("old-key");
        assertThat(captor.getValue().getRemark()).isEqualTo("更新备注");
        assertThat(vo.remark()).isEqualTo("更新备注");
    }

    @Test
    @DisplayName("REQ-67 修改模型：填写新 Key 时重新加密保存")
    void req67_updateWithNewKeyReencrypts() {
        ModelConfig existing = model(1L, "GREY");
        existing.setApiKeyCipher(apiKeyCipher.encrypt("old-key"));
        String oldCipher = existing.getApiKeyCipher();
        when(modelConfigMapper.selectById(1L)).thenReturn(existing);

        service.update(1L, new ModelCommand("GPT-4o", "OpenAI", "API",
                "https://api.openai.com/v1", "new-key", null));

        ArgumentCaptor<ModelConfig> captor = ArgumentCaptor.forClass(ModelConfig.class);
        verify(modelConfigMapper).updateById(captor.capture());
        assertThat(captor.getValue().getApiKeyCipher()).isNotEqualTo(oldCipher);
        assertThat(apiKeyCipher.decrypt(captor.getValue().getApiKeyCipher())).isEqualTo("new-key");
    }

    @Test
    @DisplayName("REQ-67 修改不存在的模型：显式 404")
    void req67_updateMissingModel_notFound() {
        when(modelConfigMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.update(99L, validCommand()))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(modelConfigMapper, never()).updateById(any(ModelConfig.class));
    }

    @Test
    @DisplayName("REQ-67 模型启停：启用/停用状态落库，未知操作显式 400")
    void req67_changeStatus() {
        ModelConfig existing = model(1L, "GREY");
        when(modelConfigMapper.selectById(1L)).thenReturn(existing);

        service.changeStatus(1L, "ENABLE");
        ArgumentCaptor<ModelConfig> captor = ArgumentCaptor.forClass(ModelConfig.class);
        verify(modelConfigMapper).updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("ENABLED");

        service.changeStatus(1L, "DISABLE");
        verify(modelConfigMapper, org.mockito.Mockito.times(2))
                .updateById(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo("DISABLED");

        assertThatThrownBy(() -> service.changeStatus(1L, "RESTART"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    @DisplayName("REQ-67 启停不存在的模型：显式 404")
    void req67_changeStatusMissingModel_notFound() {
        when(modelConfigMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.changeStatus(99L, "ENABLE"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    @DisplayName("REQ-67 删除模型：配置与配额一并删除、移出运行时并失效路由缓存，调用日志保留")
    void req67_deleteRemovesModelAndQuotaKeepsCallLog() {
        when(modelConfigMapper.selectById(1L)).thenReturn(model(1L, "ENABLED"));
        runtimeRegistry.register(new AppliedModelConfig(1L, "https://api.openai.com/v1",
                PLAIN_KEY, "GPT-4o", "API"));

        service.delete(1L);

        verify(modelQuotaMapper).delete(any());
        verify(modelConfigMapper).deleteById(1L);
        assertThat(runtimeRegistry.find(1L)).isNull();
        verify(modelRouteService).clearPolicyCache();
    }

    @Test
    @DisplayName("REQ-67 删除不存在的模型：显式 404 且不触发任何删除")
    void req67_deleteMissingModel_notFound() {
        when(modelConfigMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.delete(99L))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
        verify(modelQuotaMapper, never()).delete(any());
        verify(modelConfigMapper, never()).deleteById(99L);
        verify(modelRouteService, never()).clearPolicyCache();
    }

    @Test
    @DisplayName("AC-92 复核通过后应用模型配置：解密 Key 并进入运行时配置")
    void ac92_applyConfig_registersRuntimeConfig() {
        when(modelConfigMapper.selectById(1L)).thenReturn(model(1L, "GREY"));

        service.apply(new ApplyModelConfigCommand(1L, Map.of("source", "approval")));

        AppliedModelConfig applied = runtimeRegistry.find(1L);
        assertThat(applied).isNotNull();
        assertThat(applied.apiKey()).isEqualTo(PLAIN_KEY);
        assertThat(applied.baseUrl()).isEqualTo("https://api.openai.com/v1");
    }

    @Test
    @DisplayName("AC-92 应用配置失败：模型不存在时显式 503，不伪造成功")
    void ac92_applyMissingModel_serviceUnavailable() {
        when(modelConfigMapper.selectById(99L)).thenReturn(null);

        assertThatThrownBy(() -> service.apply(new ApplyModelConfigCommand(99L, Map.of())))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode())
                                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
    }

    @Test
    @DisplayName("AC-92 应用配置失败：模型 ID 缺失显式 400")
    void ac92_applyWithoutModelId_paramInvalid() {
        assertThatThrownBy(() -> service.apply(new ApplyModelConfigCommand(null, Map.of())))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
    }

    @Test
    @DisplayName("REQ-67 启用模型即载入运行时（无需额外 apply），停用则移出运行时")
    void req67_enableAppliesRuntimeAndDisableRemovesIt() {
        when(modelConfigMapper.selectById(1L)).thenReturn(model(1L, "GREY"));

        service.changeStatus(1L, "ENABLE");
        AppliedModelConfig enabled = runtimeRegistry.find(1L);
        assertThat(enabled).isNotNull();
        assertThat(enabled.baseUrl()).isEqualTo("https://api.openai.com/v1");
        assertThat(enabled.apiKey()).isEqualTo(PLAIN_KEY);

        service.changeStatus(1L, "DISABLE");
        assertThat(runtimeRegistry.find(1L)).isNull();
    }

    @Test
    @DisplayName("REQ-67 服务启动自动载入库中已启用模型，停用/灰度模型不载入")
    void req67_startupLoadsEnabledModelsOnly() {
        when(modelConfigMapper.selectList(any())).thenReturn(List.of(
                model(1L, "ENABLED"), model(2L, "DISABLED"), model(3L, "GREY")));

        service.loadEnabledModels();

        assertThat(runtimeRegistry.find(1L)).isNotNull();
        assertThat(runtimeRegistry.find(2L)).isNull();
        assertThat(runtimeRegistry.find(3L)).isNull();
    }

    @Test
    @DisplayName("REQ-67 启用模型 Key 密文损坏：显式 503，不写入运行时")
    void req67_enableWithBrokenCipher_serviceUnavailable() {
        ModelConfig broken = model(1L, "GREY");
        broken.setApiKeyCipher("broken-cipher");
        when(modelConfigMapper.selectById(1L)).thenReturn(broken);

        assertThatThrownBy(() -> service.changeStatus(1L, "ENABLE"))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode())
                                .isEqualTo(ErrorCode.SERVICE_UNAVAILABLE));
        assertThat(runtimeRegistry.find(1L)).isNull();
    }

    private static Stream<Arguments> invalidCommands() {
        return Stream.of(
                Arguments.of("模型名称为空", new ModelCommand(" ", "OpenAI", "API",
                        "https://api.openai.com/v1", PLAIN_KEY, null)),
                Arguments.of("服务商为空", new ModelCommand("GPT-4o", null, "API",
                        "https://api.openai.com/v1", PLAIN_KEY, null)),
                Arguments.of("接入方式非法", new ModelCommand("GPT-4o", "OpenAI", "GRPC",
                        "https://api.openai.com/v1", PLAIN_KEY, null)),
                Arguments.of("BaseURL 为空", new ModelCommand("GPT-4o", "OpenAI", "API",
                        null, PLAIN_KEY, null)),
                Arguments.of("API Key 为空", new ModelCommand("GPT-4o", "OpenAI", "API",
                        "https://api.openai.com/v1", " ", null)),
                Arguments.of("参数为空", (ModelCommand) null));
    }

    private static ModelCommand validCommand() {
        return new ModelCommand("GPT-4o", "OpenAI", "API",
                "https://api.openai.com/v1", PLAIN_KEY, "主力模型");
    }

    private ModelConfig model(long id, String status) {
        ModelConfig model = new ModelConfig();
        model.setModelId(id);
        model.setModelName("GPT-4o");
        model.setProvider("OpenAI");
        model.setAccessType("API");
        model.setBaseUrl("https://api.openai.com/v1");
        model.setApiKeyCipher(apiKeyCipher.encrypt(PLAIN_KEY));
        model.setStatus(status);
        return model;
    }
}
