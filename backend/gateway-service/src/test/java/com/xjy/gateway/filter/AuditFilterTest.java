package com.xjy.gateway.filter;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.gateway.support.AuthTestTokens;
import com.xjy.gateway.support.CapturingMessagePublisher;
import com.xjy.gateway.support.GatewayTestSupport;
import com.xjy.gateway.support.StubService;
import com.xjy.mq.MqTopic;
import com.xjy.trace.TraceContext;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 网关审计拦截测试（T011）：路径→操作映射、非审计路径不误产生、audit-log 消息字段（账号/时间/内容）。
 * Implements: plan.md#4.3 审计；plan.md#1.4 AD-02；spec.md#REQ-64、AC-66。
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@Import(GatewayTestSupport.class)
class AuditFilterTest {

    private static final StubService USER = new StubService();
    private static final StubService DATA = new StubService();

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        USER.start();
        DATA.start();
        registry.add("gateway.routes.user-service-uri", USER::uri);
        registry.add("gateway.routes.ai-service-uri", DATA::uri);
        registry.add("gateway.routes.data-service-uri", DATA::uri);
        registry.add("gateway.routes.curriculum-service-uri", DATA::uri);
        registry.add("auth.jwt.secret", () -> AuthTestTokens.SECRET);
    }

    @LocalServerPort
    private int port;

    @Autowired
    private CapturingMessagePublisher messagePublisher;

    private WebTestClient client;

    @BeforeEach
    void setUp() {
        client = WebTestClient.bindToServer().baseUrl("http://127.0.0.1:" + port).build();
        messagePublisher.clear();
    }

    @AfterAll
    static void stopStubs() {
        USER.close();
        DATA.close();
    }

    @Test
    void mappedMutation_publishesAuditLogWithAccountTimeAndContent() throws Exception {
        String traceId = client.post().uri("/api/v1/admin/accounts")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk()
                .returnResult(String.class)
                .getResponseHeaders()
                .getFirst(TraceContext.HEADER_NAME);

        List<CapturingMessagePublisher.PublishedMessage> messages = messagePublisher.messages();
        assertThat(messages).hasSize(1);
        CapturingMessagePublisher.PublishedMessage message = messages.get(0);
        assertThat(message.topic()).isEqualTo(MqTopic.AUDIT_LOG);
        assertThat(message.businessKey()).isEqualTo(traceId);

        JsonNode payload = new ObjectMapper().readTree(message.payload());
        assertThat(payload.get("userId").asLong()).isEqualTo(AuthTestTokens.USER_ID);
        assertThat(payload.get("operation").asText()).isEqualTo("创建账号");
        assertThat(payload.get("method").asText()).isEqualTo("POST");
        assertThat(payload.get("path").asText()).isEqualTo("/api/v1/admin/accounts");
        assertThat(payload.get("traceId").asText()).isEqualTo(traceId);
        assertThat(payload.get("occurredAt").asText()).isNotBlank();
    }

    @Test
    void readRequest_producesNoAuditMessage() {
        client.get().uri("/api/v1/brand/stats")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        assertThat(messagePublisher.messages()).isEmpty();
    }

    @Test
    void unmappedMutation_producesNoAuditMessage() {
        client.post().uri("/api/v1/global/search")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        assertThat(messagePublisher.messages()).isEmpty();
    }

    @Test
    @DisplayName("AC-59 数据质量维护（编辑/删除/重复标记）记入操作日志（/api/v1/data/records/**）")
    void dataQualityMaintenance_publishesAuditLogForQualityOperations() throws Exception {
        client.put().uri("/api/v1/data/records/9/duplicate-flag")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .header(HttpHeaders.CONTENT_TYPE, "application/json")
                .bodyValue("{\"duplicate\":false}")
                .exchange()
                .expectStatus().isOk();
        client.delete().uri("/api/v1/data/records/9")
                .header(HttpHeaders.AUTHORIZATION, AuthTestTokens.bearer())
                .exchange()
                .expectStatus().isOk();

        List<CapturingMessagePublisher.PublishedMessage> messages = messagePublisher.messages();
        assertThat(messages).hasSize(2);
        JsonNode unmark = new ObjectMapper().readTree(messages.get(0).payload());
        assertThat(unmark.get("operation").asText()).isEqualTo("数据质量维护");
        assertThat(unmark.get("method").asText()).isEqualTo("PUT");
        assertThat(unmark.get("path").asText()).isEqualTo("/api/v1/data/records/9/duplicate-flag");
        JsonNode delete = new ObjectMapper().readTree(messages.get(1).payload());
        assertThat(delete.get("operation").asText()).isEqualTo("数据质量维护");
        assertThat(delete.get("method").asText()).isEqualTo("DELETE");
        assertThat(delete.get("path").asText()).isEqualTo("/api/v1/data/records/9");
    }
}
