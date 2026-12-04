package com.xjy.gateway.support;

import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 下游服务桩：记录收到的路径与请求头，并返回统一响应格式（测试专用）。
 */
public final class StubService {

    private HttpServer server;
    private volatile String lastPath;
    private volatile String lastTraceId;
    private volatile Map<String, String> lastHeaders = Map.of();

    public void start() {
        if (server != null) {
            return;
        }
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                lastPath = exchange.getRequestURI().getPath();
                Map<String, String> headers = new HashMap<>();
                exchange.getRequestHeaders().forEach((name, values) ->
                        headers.put(name.toLowerCase(Locale.ROOT), values.isEmpty() ? "" : values.get(0)));
                lastHeaders = headers;
                lastTraceId = headers.get("x-trace-id");
                byte[] body = "{\"code\":\"0\",\"message\":\"操作成功\",\"data\":\"stub\",\"traceId\":\"stub\"}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            server.start();
        } catch (IOException e) {
            throw new IllegalStateException("下游桩服务启动失败", e);
        }
    }

    public String uri() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    public void close() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
    }

    public String lastPath() {
        return lastPath;
    }

    public String lastTraceId() {
        return lastTraceId;
    }

    public String header(String name) {
        return lastHeaders.get(name.toLowerCase(Locale.ROOT));
    }
}
