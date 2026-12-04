package com.xjy.ai.service;

import com.xjy.ai.mq.TaggingModelClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.Locale;
import java.util.Map;

/**
 * 岗位族归类打标：固定 4 类（SOFTWARE_RD 软件研发 / DATA_AI 数据与 AI / TEST_OPS 测试运维 /
 * PRODUCT_DESIGN 产品设计），不符合 4 类的不打岗位族标签（NULL，且不计入有效职位，INV-02）；
 * 人工校正后以校正结果为准。提示词在模型调用实现层代码配置（spec §9），无界面维护。
 * Implements: spec.md#REQ-11、AC-13、INV-02；db-design.md#CK-04 岗位族枚举。
 */
@Service
public class JobFamilyService {

    static final String SOFTWARE_RD = "SOFTWARE_RD";
    static final String DATA_AI = "DATA_AI";
    static final String TEST_OPS = "TEST_OPS";
    static final String PRODUCT_DESIGN = "PRODUCT_DESIGN";

    private static final Map<String, String> FAMILY_CODES = Map.ofEntries(
            Map.entry(SOFTWARE_RD, SOFTWARE_RD), Map.entry("软件研发", SOFTWARE_RD),
            Map.entry(DATA_AI, DATA_AI), Map.entry("数据与 AI", DATA_AI),
            Map.entry("数据与AI", DATA_AI),
            Map.entry(TEST_OPS, TEST_OPS), Map.entry("测试运维", TEST_OPS),
            Map.entry(PRODUCT_DESIGN, PRODUCT_DESIGN), Map.entry("产品设计", PRODUCT_DESIGN));

    private final ObjectProvider<TaggingModelClient> modelClientProvider;

    public JobFamilyService(ObjectProvider<TaggingModelClient> modelClientProvider) {
        this.modelClientProvider = modelClientProvider;
    }

    /** 调用模型归类并归一为 4 类编码；无法归类返回 null（不打标签）。 */
    public TaggingModelClient.CallResult<String> classify(long modelId, String jobName,
                                                          String jobDescription) {
        if (jobName == null || jobName.isBlank()) {
            throw new IllegalArgumentException("岗位族归类缺少岗位名称");
        }
        TaggingModelClient client = modelClientProvider.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("AI 模型客户端未接入，岗位族归类无法执行");
        }
        TaggingModelClient.CallResult<String> result =
                client.classifyJobFamily(modelId, jobName, jobDescription);
        if (result == null) {
            throw new IllegalStateException("岗位族归类结果为空：jobName=" + jobName);
        }
        return new TaggingModelClient.CallResult<>(normalize(result.value()),
                result.tokenUsage());
    }

    /**
     * 人工校正优先：校正值合法时以校正值为准；校正为空沿用 AI 结果；
     * 校正值不在 4 类枚举内显式失败（不静默降级）。
     * Implements: spec.md#AC-13。
     */
    public String resolve(String aiJobFamily, String correctedJobFamily) {
        if (correctedJobFamily != null && !correctedJobFamily.isBlank()) {
            String corrected = normalize(correctedJobFamily);
            if (corrected == null) {
                throw new IllegalArgumentException(
                        "人工校正岗位族非法（仅 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN）："
                                + correctedJobFamily);
            }
            return corrected;
        }
        return normalize(aiJobFamily);
    }

    /** 有效职位口径：仅固定 4 类岗位族计入（INV-02）。 */
    public boolean countsAsValidPosition(String jobFamily) {
        return normalize(jobFamily) != null;
    }

    private static String normalize(String raw) {
        if (raw == null) {
            return null;
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        return FAMILY_CODES.get(trimmed.toUpperCase(Locale.ROOT));
    }
}
