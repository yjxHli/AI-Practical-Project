package com.xjy.user.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.user.client.NacosConfigClient;
import com.xjy.user.model.ParamVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * T300：参数配置测试（AC-75、AC-92）。
 * 依据：spec.md#REQ-63、REQ-74、AC-75、AC-92；plan.md#1.4 AD-17、#3.2 /admin/params。
 * 不建 sys_param：仅经 Nacos OpenAPI 读写，无任何 DB 参数表依赖。
 */
class ParamConfigServiceTest {

    private final NacosConfigClient nacosConfigClient = mock(NacosConfigClient.class);
    private final ObjectMapper objectMapper = new ObjectMapper();
    private ParamConfigService service;

    @BeforeEach
    void setUp() {
        service = new ParamConfigService(nacosConfigClient, objectMapper);
    }

    @Test
    @DisplayName("AC-75 参数列表：读取 Nacos 当前值，缺省项回退默认值并带说明")
    void ac75_listReadsNacosCurrentValues() {
        when(nacosConfigClient.fetchContent())
                .thenReturn("{\"skill.heat.frequencyWeight\":\"0.5\"}");

        List<ParamVO> params = service.list();

        assertThat(params).extracting(ParamVO::key)
                .contains("skill.heat.frequencyWeight", "import.match.timeoutMinutes");
        ParamVO frequency = params.stream()
                .filter(param -> "skill.heat.frequencyWeight".equals(param.key()))
                .findFirst().orElseThrow();
        assertThat(frequency.value()).isEqualTo("0.5");
        assertThat(frequency.description()).isEqualTo("技能热度-需求频次权重");
        ParamVO timeout = params.stream()
                .filter(param -> "import.match.timeoutMinutes".equals(param.key()))
                .findFirst().orElseThrow();
        assertThat(timeout.value()).isEqualTo("30");
    }

    @Test
    @DisplayName("AC-92 提交参数变更：仅生成复核快照，不直接发布 Nacos")
    void ac92_updatePayloadDoesNotPublish() {
        Map<String, Object> payload = service.updatePayload("import.match.timeoutMinutes",
                "45", "匹配超时分钟数");

        assertThat(payload).containsEntry("key", "import.match.timeoutMinutes")
                .containsEntry("value", "45")
                .containsEntry("description", "匹配超时分钟数");
        verifyNoInteractions(nacosConfigClient);
    }

    @Test
    @DisplayName("AC-92 复核通过后发布：合并当前配置并写回 Nacos（发布即生效）")
    void ac92_publishMergesAndWritesNacos() {
        when(nacosConfigClient.fetchContent())
                .thenReturn("{\"skill.heat.frequencyWeight\":\"0.4\"}");

        service.publish(Map.of("key", "import.match.timeoutMinutes", "value", "45"));

        ArgumentCaptor<String> content = ArgumentCaptor.forClass(String.class);
        verify(nacosConfigClient).publishContent(content.capture());
        assertThat(content.getValue()).contains("\"skill.heat.frequencyWeight\":\"0.4\"")
                .contains("\"import.match.timeoutMinutes\":\"45\"");
    }

    @Test
    @DisplayName("AC-92 发布失败：显式抛错交由复核编排告警，复核单不回退")
    void ac92_publishFailureExplicit() {
        when(nacosConfigClient.fetchContent()).thenReturn("{}");
        doThrow(new IllegalStateException("Nacos 配置发布失败"))
                .when(nacosConfigClient).publishContent(anyString());

        assertThatThrownBy(() -> service.publish(
                Map.of("key", "import.match.timeoutMinutes", "value", "45")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("参数发布失败")
                .hasMessageContaining("import.match.timeoutMinutes");
    }

    @Test
    @DisplayName("AC-75 未知参数键：显式 400，不生成复核快照")
    void ac75_unknownKeyRejected() {
        assertThatThrownBy(() -> service.updatePayload("unknown.key", "1", null))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));
        verifyNoInteractions(nacosConfigClient);
    }

    @Test
    @DisplayName("AC-75 参数值非数值：显式 400，不写 Nacos")
    void ac75_invalidValueRejected() {
        assertThatThrownBy(() -> service.updatePayload("skill.heat.frequencyWeight", "abc", null))
                .isInstanceOfSatisfying(ApiException.class,
                        ex -> assertThat(ex.getErrorCode()).isEqualTo(ErrorCode.PARAM_INVALID));

        verify(nacosConfigClient, never()).publishContent(anyString());
    }

    @Test
    @DisplayName("AC-75 Nacos 配置内容损坏：显式失败，不静默使用空配置")
    void ac75_corruptedConfigExplicitFailure() {
        when(nacosConfigClient.fetchContent()).thenReturn("not-json");

        assertThatThrownBy(() -> service.list())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Nacos 参数配置解析失败");
    }
}
