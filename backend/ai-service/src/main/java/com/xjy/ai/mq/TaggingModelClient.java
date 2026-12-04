package com.xjy.ai.mq;

import java.util.List;

/**
 * 打标模型调用端口：四类打标（技能抽取、AI 协同、软数智云、岗位族）各自一次模型调用；
 * 提示词在实现层代码配置（spec §9），不提供界面维护。调用方传入已路由选定的模型标识。
 * Implements: spec.md#REQ-56、REQ-09、REQ-10、REQ-11；plan.md#4.4 ai-tagging-task/result。
 */
public interface TaggingModelClient {

    /** 技能/工具/工程能力三类抽取标签并附分析置信度。 */
    CallResult<SkillExtraction> extractSkillTags(long modelId, String jobName,
                                                 String jobDescription);

    /**
     * 批量技能抽取：一次请求处理多条岗位，返回结果按 input.recordId 对应。
     * 默认不支持批量，由具体模型客户端覆盖；不支持时调用方应回退单条抽取。
     */
    default CallResult<List<BatchSkillExtraction>> extractSkillTagsBatch(
            long modelId, List<JobInput> jobs) {
        throw new UnsupportedOperationException("当前模型客户端不支持批量技能抽取");
    }

    /** 批量抽取输入：记录主键 + 岗位名称 + 已压缩的岗位描述。 */
    record JobInput(long recordId, String jobName, String jobDescription) {
    }

    /** 批量抽取单条结果。 */
    record BatchSkillExtraction(long recordId, List<SkillTag> skills, List<SkillTag> tools,
                                List<SkillTag> engineeringAbilities, String confidence) {
    }

    /** AI 协同岗位判定与子类输出（AI_APP_DEV / AI_TEST_OPS，非协同子类为空）。 */
    CallResult<AiCollabTagging> tagAiCollab(long modelId, String jobName, String jobDescription);

    /** 软数智云企业判定：入参 {id, companyName}，输出 aiFlag 0/1。 */
    CallResult<SoftCloudTagging> tagSoftDigitalCloud(long modelId, long companyId,
                                                     String companyName);

    /** 岗位族归类：输出固定 4 类之一，无法归类时输出 null。 */
    CallResult<String> classifyJobFamily(long modelId, String jobName, String jobDescription);

    record CallResult<T>(T value, long tokenUsage) {
    }

    record SkillExtraction(List<SkillTag> skills, List<SkillTag> tools,
                           List<SkillTag> engineeringAbilities, String confidence) {
    }

    /** 抽取标签：名称 + JD 原文依据 + AI 相关信号（0/1）。 */
    record SkillTag(String name, String evidence, int aiSignal) {
    }

    record AiCollabTagging(boolean aiCollab, String subtype) {
    }

    record SoftCloudTagging(int aiFlag) {
    }
}
