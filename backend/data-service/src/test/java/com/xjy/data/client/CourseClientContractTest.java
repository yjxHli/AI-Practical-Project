package com.xjy.data.client;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.data.model.SkillSnapshotVO;
import feign.Feign;
import feign.FeignException;
import feign.RequestTemplate;
import feign.Response;
import feign.Util;
import feign.codec.Decoder;
import feign.codec.EncodeException;
import feign.codec.Encoder;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.support.SpringMvcContract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T161：data-service → curriculum-service 技能快照 OpenFeign 契约测试（双端字段一致、503 显式失败）。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`、#5.1 OpenFeign 契约；spec.md#REQ-15、AC-19、UH-17。
 */
class CourseClientContractTest {

    private MockWebServer server;
    private CourseClient client;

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
                .target(CourseClient.class, baseUrl);
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    @Test
    @DisplayName("AC-19 技能快照契约：GET /internal/course/skill-snapshot，standardTagIds 双端一致")
    void ac19_skillSnapshotContract() throws Exception {
        server.enqueue(new MockResponse()
                .setResponseCode(200)
                .addHeader("Content-Type", "application/json")
                .setBody("{\"standardTagIds\":[2,3,4,5]}"));

        SkillSnapshotVO snapshot = client.skillSnapshot();

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/internal/course/skill-snapshot");
        assertThat(snapshot.standardTagIds()).containsExactly(2L, 3L, 4L, 5L);
    }

    @Test
    @DisplayName("UH-17 课程服务不可用：503 显式失败，不返回空集合蒙混")
    void uh17_courseServiceUnavailable_throwsExplicitly() {
        server.enqueue(new MockResponse().setResponseCode(503));

        assertThatThrownBy(() -> client.skillSnapshot())
                .isInstanceOfSatisfying(FeignException.class,
                        ex -> assertThat(ex.status()).isEqualTo(503));
    }

    /** 契约测试用最小 JSON 编码器（与 AiClientContractTest 一致，不引入额外 Feign 编解码依赖）。 */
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
