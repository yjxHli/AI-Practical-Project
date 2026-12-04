package com.xjy.data.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.MappingSuggestionVO;
import com.xjy.data.model.PredictYearsRequest;
import com.xjy.data.model.PredictYearsVO;
import com.xjy.data.model.PreMappingRequest;
import feign.Feign;
import feign.FeignException;
import feign.RequestTemplate;
import feign.Response;
import feign.Util;
import feign.codec.Decoder;
import feign.codec.EncodeException;
import feign.codec.Encoder;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T078：data-service → ai-service 预映射 OpenFeign 契约测试（Mock WebServer 双端字段一致、503 显式失败）。
 * Implements: plan.md#3.2 /internal/ai/pre-mapping、#5.1 OpenFeign 契约；spec.md#REQ-04、AC-77、UH-04。
 */
class AiClientContractTest {

    private MockWebServer server;
    private AiClient client;

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        String baseUrl = server.url("/").toString();
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        client = Feign.builder()
                .contract(new SpringMvcContract())
                .encoder(new JsonEncoder())
                .decoder(new JsonDecoder())
                .target(AiClient.class, baseUrl);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    @DisplayName("AC-77 预映射契约：POST /internal/ai/pre-mapping，入参 headers/firstRow，响应含固定拼写字段")
    void ac77_preMappingContract() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("[{\"mappingField\":\"行业\",\"databseFieldKey\":\"industry\","
                        + "\"databseFieldValue\":\"互联网\",\"matchType\":\"同义匹配\","
                        + "\"level\":\"89%\",\"status\":\"已映射\"}]"));

        List<MappingSuggestionVO> suggestions = client.preMapping(
                new PreMappingRequest(List.of("行业"), List.of("互联网")));

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/internal/ai/pre-mapping");
        assertThat(request.getBody().readUtf8())
                .contains("\"headers\":[\"行业\"]")
                .contains("\"firstRow\":[\"互联网\"]");
        assertThat(suggestions).containsExactly(
                new MappingSuggestionVO("行业", "industry", "互联网", "同义匹配", "89%", "已映射"));
    }

    @Test
    @DisplayName("UH-04 ai-service 不可用：503 显式失败，不返回空集合蒙混")
    void uh04_aiServiceUnavailable_throwsExplicitly() {
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.preMapping(new PreMappingRequest(List.of("行业"), List.of())))
                .isInstanceOfSatisfying(FeignException.class,
                        ex -> assertThat(ex.status()).isEqualTo(503));
    }

    @Test
    @DisplayName("AC-35 预测年份契约：POST /internal/ai/predict-years，series 入参，value/available 响应")
    void ac35_predictYearsContract() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"value\":1234.5,\"available\":true,"
                        + "\"note\":\"基于最近3个月移动平均外推12个月合计\"}"));

        PredictYearsVO prediction =
                client.predictYears(new PredictYearsRequest(List.of(10.0, 12.0, 11.0)));

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/internal/ai/predict-years");
        assertThat(request.getBody().readUtf8()).contains("\"series\":[10.0,12.0,11.0]");
        assertThat(prediction).isEqualTo(new PredictYearsVO(
                1234.5, true, "基于最近3个月移动平均外推12个月合计"));
    }

    /** 契约测试用最小 JSON 编码器（不引入额外 Feign 编解码依赖）。 */
    private static final class JsonEncoder implements Encoder {

        private final ObjectMapper objectMapper = new ObjectMapper();

        @Override
        public void encode(Object object, Type bodyType, RequestTemplate template) {
            try {
                template.header("Content-Type", "application/json");
                template.body(objectMapper.writeValueAsString(object));
            } catch (JsonProcessingException ex) {
                throw new EncodeException(ex.getMessage(), ex);
            }
        }
    }

    private static final class JsonDecoder implements Decoder {

        private final ObjectMapper objectMapper = new ObjectMapper();

        @Override
        public Object decode(Response response, Type type) throws IOException {
            if (response.body() == null) {
                return null;
            }
            String body = Util.toString(response.body().asReader(StandardCharsets.UTF_8));
            return objectMapper.readValue(body, objectMapper.getTypeFactory().constructType(type));
        }
    }
}
