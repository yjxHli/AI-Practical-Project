package com.xjy.data.collect;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * T290：文件下载客户端测试（Mock HTTP 服务，白名单与失败显式）。
 * 依据：spec.md#REQ-75、AC-93；plan.md#1.4 AD-15（文件拉取，无爬虫）。
 */
class FileFetchClientTest {

    @TempDir
    Path downloadDir;

    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/jobs.xlsx", exchange -> {
            byte[] body = "AAAABBBB".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/octet-stream");
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.createContext("/broken.csv", exchange -> {
            byte[] body = "error".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void tearDown() {
        server.stop(0);
    }

    @Test
    @DisplayName("AC-93 文件拉取：下载成功落盘，返回文件名与大小")
    void ac93_fetchWritesFile() throws IOException {
        FileFetchClient client = new FileFetchClient(downloadDir, Set.of("127.0.0.1"),
                Duration.ofSeconds(5));

        FileFetchClient.FetchedFile fetched = client.fetch(baseUrl + "/jobs.xlsx");

        assertThat(fetched.fileName()).isEqualTo("jobs.xlsx");
        assertThat(fetched.size()).isEqualTo(8L);
        assertThat(Files.readString(fetched.path())).isEqualTo("AAAABBBB");
    }

    @Test
    @DisplayName("AC-93 非白名单主机显式拒绝，不发起下载")
    void ac93_hostNotAllowedRejected() {
        FileFetchClient client = new FileFetchClient(downloadDir, Set.of("data.example.com"),
                Duration.ofSeconds(5));

        assertThatThrownBy(() -> client.fetch(baseUrl + "/jobs.xlsx"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("白名单");
    }

    @Test
    @DisplayName("AC-93 下载失败（HTTP 500）显式抛出诊断信息，不静默跳过")
    void ac93_httpErrorExplicit() {
        FileFetchClient client = new FileFetchClient(downloadDir, Set.of("127.0.0.1"),
                Duration.ofSeconds(5));

        assertThatThrownBy(() -> client.fetch(baseUrl + "/broken.csv"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("500");
    }
}
