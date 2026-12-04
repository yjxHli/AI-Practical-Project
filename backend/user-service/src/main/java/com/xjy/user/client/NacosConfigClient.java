package com.xjy.user.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestTemplate;

/**
 * Nacos OpenAPI 客户端：读取/发布指定 namespace（tenant）/group/DataId 的配置内容。
 * 目标由 xjy.params.nacos.* 配置项指定；发布返回非 true 视为失败显式抛错（INV-07）。
 * Implements: spec.md#REQ-63、AC-75；plan.md#1.4 AD-17。
 */
@Component
public class NacosConfigClient {

    private final RestTemplate restTemplate;
    private final String baseUrl;
    private final String dataId;
    private final String group;
    private final String tenant;

    public NacosConfigClient(RestTemplateBuilder restTemplateBuilder,
                             @Value("${xjy.params.nacos.base-url:http://localhost:8848}")
                             String baseUrl,
                             @Value("${xjy.params.nacos.data-id:talent-insight-params.json}")
                             String dataId,
                             @Value("${xjy.params.nacos.group:DEFAULT_GROUP}") String group,
                             @Value("${xjy.params.nacos.tenant:}") String tenant) {
        this.restTemplate = restTemplateBuilder.build();
        this.baseUrl = baseUrl;
        this.dataId = dataId;
        this.group = group;
        this.tenant = tenant;
    }

    /** 读取配置内容；配置不存在返回 null（由调用方回退默认值）。 */
    public String fetchContent() {
        String url = baseUrl
                + "/nacos/v1/cs/configs?dataId={dataId}&group={group}&tenant={tenant}";
        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class,
                    dataId, group, tenant);
            return response.getStatusCode().is2xxSuccessful() ? response.getBody() : null;
        } catch (HttpClientErrorException.NotFound ex) {
            return null;
        }
    }

    /** 发布配置内容：Nacos 返回 true 才视为成功，否则显式失败。 */
    public void publishContent(String content) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("dataId", dataId);
        form.add("group", group);
        form.add("content", content);
        if (tenant != null && !tenant.isBlank()) {
            form.add("tenant", tenant);
        }
        String result = restTemplate.postForObject(baseUrl + "/nacos/v1/cs/configs", form,
                String.class);
        if (!"true".equalsIgnoreCase(result)) {
            throw new IllegalStateException("Nacos 配置发布失败：dataId=" + dataId);
        }
    }
}
