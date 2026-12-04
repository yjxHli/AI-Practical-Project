package com.xjy.data.collect;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 采集文件下载客户端：HTTP GET 落盘，仅文件拉取、无爬虫。
 * 白名单 collect.allowed-hosts 为空时不限制主机（本地开发）；配置后仅允许列出的主机。
 * Implements: spec.md#REQ-75、AC-93；plan.md#1.4 AD-15。
 */
@Component
public class FileFetchClient {

    private final Path downloadDir;
    private final Set<String> allowedHosts;
    private final Duration timeout;
    private final HttpClient httpClient;

    @Autowired
    public FileFetchClient(@Value("${collect.download-dir:./data/collect}") String downloadDir,
                           @Value("${collect.allowed-hosts:}") String allowedHosts,
                           @Value("${collect.timeout-seconds:30}") long timeoutSeconds) {
        this(Path.of(downloadDir), parseHosts(allowedHosts), Duration.ofSeconds(timeoutSeconds));
    }

    FileFetchClient(Path downloadDir, Set<String> allowedHosts, Duration timeout) {
        this.downloadDir = downloadDir;
        this.allowedHosts = allowedHosts.stream()
                .map(host -> host.toLowerCase(Locale.ROOT))
                .collect(Collectors.toUnmodifiableSet());
        this.timeout = timeout;
        this.httpClient = HttpClient.newBuilder().connectTimeout(timeout).build();
    }

    public FetchedFile fetch(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("采集目标地址非法：" + url, ex);
        }
        assertAllowed(uri.getHost());

        HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout).GET().build();
        HttpResponse<byte[]> response;
        try {
            response = httpClient.send(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("下载失败：" + ex.getMessage(), ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("下载被中断：" + url, ex);
        }
        if (response.statusCode() != 200) {
            throw new IllegalStateException("下载失败，HTTP " + response.statusCode() + "：" + url);
        }

        byte[] body = response.body();
        String fileName = fileNameOf(uri);
        try {
            Files.createDirectories(downloadDir);
            Path target = Files.createTempFile(downloadDir, "collect-", "-" + fileName);
            Files.write(target, body);
            return new FetchedFile(target, fileName, body.length);
        } catch (IOException ex) {
            throw new IllegalStateException("下载文件落盘失败：" + ex.getMessage(), ex);
        }
    }

    private void assertAllowed(String host) {
        if (allowedHosts.isEmpty()) {
            return;
        }
        if (host == null || !allowedHosts.contains(host.toLowerCase(Locale.ROOT))) {
            throw new IllegalStateException("目标主机不在采集白名单：" + host);
        }
    }

    private static String fileNameOf(URI uri) {
        String path = uri.getPath() == null ? "" : uri.getPath();
        String name = path.substring(path.lastIndexOf('/') + 1);
        String sanitized = name.replaceAll("[^A-Za-z0-9._-]", "_");
        return sanitized.isBlank() ? "collect-download.csv" : sanitized;
    }

    private static Set<String> parseHosts(String allowedHosts) {
        if (allowedHosts == null || allowedHosts.isBlank()) {
            return Set.of();
        }
        return Arrays.stream(allowedHosts.split(","))
                .map(String::trim)
                .filter(host -> !host.isEmpty())
                .collect(Collectors.toSet());
    }

    /** 下载结果：落盘路径、原始文件名与字节数。 */
    public record FetchedFile(Path path, String fileName, long size) {
    }
}
