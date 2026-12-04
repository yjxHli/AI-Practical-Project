package com.xjy.ai.service;

import com.xjy.ai.mq.TaggingModelClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * AI 技能抽取：从岗位文本抽取技能/工具/工程能力三类标签并保留（去空白、去重、保序）。
 * 模型输出缺少分类或整体为空时显式失败，不产出不完整结果；抽取结果由打标消费者经
 * ai-tagging-result 回发 data-service（INV-03 只增保留）。
 * 提示词在模型调用实现层代码配置（spec §9），无界面维护。
 * Implements: spec.md#REQ-09、AC-11、AC-12；plan.md#5.2 ①；INV-03。
 */
@Service
public class SkillExtractService {

    private final ObjectProvider<TaggingModelClient> modelClientProvider;

    public SkillExtractService(ObjectProvider<TaggingModelClient> modelClientProvider) {
        this.modelClientProvider = modelClientProvider;
    }

    /** 抽取三类标签；模型不可用/输出不完整时显式抛出，由调用方保留诊断并重试。 */
    public TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> extract(
            long modelId, String jobName, String jobDescription) {
        if (jobName == null || jobName.isBlank()) {
            throw new IllegalArgumentException("技能抽取缺少岗位名称");
        }
        TaggingModelClient client = modelClientProvider.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("AI 模型客户端未接入，技能抽取无法执行");
        }
        TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> result =
                client.extractSkillTags(modelId, jobName, jobDescription);
        if (result == null || result.value() == null) {
            throw new IllegalStateException("技能抽取结果为空：jobName=" + jobName);
        }
        TaggingModelClient.SkillExtraction value = result.value();
        return new TaggingModelClient.CallResult<>(
                new TaggingModelClient.SkillExtraction(
                        normalize("技能", value.skills()),
                        normalize("工具", value.tools()),
                        normalize("工程能力", value.engineeringAbilities()),
                        value.confidence()),
                result.tokenUsage());
    }

    /**
     * 批量抽取技能标签：优先使用模型客户端的批量能力；客户端不支持时回退逐条抽取。
     * 返回结果与输入 jobs 按 recordId 对应。
     */
    public TaggingModelClient.CallResult<List<TaggingModelClient.BatchSkillExtraction>>
    extractBatch(long modelId, List<TaggingModelClient.JobInput> jobs) {
        if (jobs == null || jobs.isEmpty()) {
            return new TaggingModelClient.CallResult<>(List.of(), 0);
        }
        TaggingModelClient client = modelClientProvider.getIfAvailable();
        if (client == null) {
            throw new IllegalStateException("AI 模型客户端未接入，批量技能抽取无法执行");
        }
        try {
            TaggingModelClient.CallResult<List<TaggingModelClient.BatchSkillExtraction>> result =
                    client.extractSkillTagsBatch(modelId, jobs);
            if (result == null || result.value() == null) {
                throw new IllegalStateException("批量技能抽取结果为空");
            }
            return new TaggingModelClient.CallResult<>(normalizeBatch(result.value()),
                    result.tokenUsage());
        } catch (UnsupportedOperationException ex) {
            List<TaggingModelClient.BatchSkillExtraction> results = new java.util.ArrayList<>();
            long tokens = 0;
            for (TaggingModelClient.JobInput job : jobs) {
                TaggingModelClient.CallResult<TaggingModelClient.SkillExtraction> single =
                        extract(modelId, job.jobName(), job.jobDescription());
                TaggingModelClient.SkillExtraction value = single.value();
                results.add(new TaggingModelClient.BatchSkillExtraction(job.recordId(),
                        value.skills(), value.tools(), value.engineeringAbilities(),
                        value.confidence()));
                tokens += single.tokenUsage();
            }
            return new TaggingModelClient.CallResult<>(results, tokens);
        }
    }

    private static List<TaggingModelClient.BatchSkillExtraction> normalizeBatch(
            List<TaggingModelClient.BatchSkillExtraction> values) {
        List<TaggingModelClient.BatchSkillExtraction> results = new java.util.ArrayList<>();
        for (TaggingModelClient.BatchSkillExtraction value : values) {
            if (value == null || value.recordId() <= 0) {
                throw new IllegalStateException("批量技能抽取结果缺少记录主键");
            }
            results.add(new TaggingModelClient.BatchSkillExtraction(value.recordId(),
                    normalize("技能", value.skills()), normalize("工具", value.tools()),
                    normalize("工程能力", value.engineeringAbilities()), value.confidence()));
        }
        return results;
    }

    private static List<TaggingModelClient.SkillTag> normalize(
            String category, List<TaggingModelClient.SkillTag> tags) {
        if (tags == null) {
            throw new IllegalStateException("技能抽取结果缺少" + category + "分类");
        }
        Map<String, TaggingModelClient.SkillTag> byName = new LinkedHashMap<>();
        for (TaggingModelClient.SkillTag tag : tags) {
            if (tag == null || tag.name() == null || tag.name().isBlank()) {
                continue;
            }
            String name = tag.name().trim();
            byName.putIfAbsent(name,
                    new TaggingModelClient.SkillTag(name, tag.evidence(), tag.aiSignal()));
        }
        return List.copyOf(byName.values());
    }
}
