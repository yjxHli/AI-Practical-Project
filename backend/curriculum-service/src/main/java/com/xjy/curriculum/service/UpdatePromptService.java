package com.xjy.curriculum.service;

import com.xjy.curriculum.client.IndustryTagClient;
import com.xjy.curriculum.mapper.TagSyncMapper;
import com.xjy.curriculum.mapper.UpdateHintMapper;
import com.xjy.curriculum.model.IndustryTagHeat;
import com.xjy.curriculum.model.UpdateHintEntity;
import com.xjy.curriculum.model.UpdatePromptVO;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 技能变化对课程更新提示：按滚动 12 个月技能增长率 + 课程覆盖情况生成六状态提示，
 * 全量重建 update_hint 并标记待更新/高优先级（ASM-16）。
 * 增长率不可计算时显式维持现状，不伪造；"生成更新建议"由 CourseUpdateSuggestionService 生成课程内容类建议（T318）。
 * Implements: spec.md#REQ-54、AC-54、ASM-16；plan.md#3.2 `/course-updates/prompts`；db-design.md#TABLE-40。
 */
@Service
public class UpdatePromptService {

    static final String STATUS_PRIORITY_ADD = "优先新增";
    static final String STATUS_SUGGEST_ADD = "建议增补";
    static final String STATUS_COURSE_STRENGTHEN = "课程补强";
    static final String STATUS_BASIC_MATCH = "基本匹配";
    static final String STATUS_COVERAGE_ENOUGH = "覆盖充分";
    static final String STATUS_MAINTAIN = "维持现状";

    /** TABLE-40 growth_rate DECIMAL(5,2) 存储上限，超出按边界截断保证落库一致。 */
    private static final double GROWTH_STORAGE_LIMIT = 999.99;

    private final IndustryTagClient industryTagClient;
    private final TagSyncMapper tagSyncMapper;
    private final UpdateHintMapper updateHintMapper;

    public UpdatePromptService(IndustryTagClient industryTagClient, TagSyncMapper tagSyncMapper,
                               UpdateHintMapper updateHintMapper) {
        this.industryTagClient = industryTagClient;
        this.tagSyncMapper = tagSyncMapper;
        this.updateHintMapper = updateHintMapper;
    }

    @Transactional
    public List<UpdatePromptVO> prompts() {
        List<IndustryTagHeat> heat = industryTagClient.fetchHeat();
        if (heat == null) {
            throw new IllegalStateException(
                    "技能热度同步源不可用：data-service 未返回技能热度清单");
        }
        Map<String, Long> coverage = new HashMap<>();
        for (TagSyncMapper.TagCoverage row : tagSyncMapper.listIndustryCoverage()) {
            coverage.put(row.sourceTagRef(), row.coveredCount());
        }
        List<UpdatePromptVO> prompts = new ArrayList<>(heat.size());
        for (IndustryTagHeat tag : heat) {
            validate(tag);
            boolean covered = coverage.getOrDefault(tag.sourceTagRef(), 0L) > 0;
            prompts.add(evaluate(tag, covered));
        }
        prompts.sort(Comparator.comparing(UpdatePromptVO::highPriority).reversed()
                .thenComparing(UpdatePromptVO::growthRate,
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(UpdatePromptVO::skillName));
        updateHintMapper.deleteAll();
        for (UpdatePromptVO prompt : prompts) {
            updateHintMapper.insert(toEntity(prompt));
        }
        return prompts;
    }

    /** 只读读取已持久化的更新提示（不重建、不写入）；表空时返回空集合。 */
    public List<UpdatePromptVO> storedPrompts() {
        List<UpdatePromptVO> prompts = new ArrayList<>();
        for (UpdateHintEntity entity : updateHintMapper.selectAll()) {
            prompts.add(new UpdatePromptVO(entity.getStdTagRef(), entity.getSkillName(),
                    entity.getGrowthRate(), entity.getCourseCoverage(),
                    entity.getSuggestionText(), entity.isPendingUpdate(),
                    entity.isHighPriority()));
        }
        return prompts;
    }

    /** 六状态符号规则（用户裁决）：未覆盖优先新增/建议增补；已覆盖课程补强/基本匹配/覆盖充分。 */
    private static UpdatePromptVO evaluate(IndustryTagHeat tag, boolean covered) {
        Double growth = clampGrowth(tag.growthRate());
        String status;
        boolean pending;
        boolean highPriority;
        if (growth == null) {
            status = STATUS_MAINTAIN;
            pending = false;
            highPriority = false;
        } else if (!covered) {
            if (growth > 0) {
                status = STATUS_PRIORITY_ADD;
                pending = true;
                highPriority = true;
            } else {
                status = STATUS_SUGGEST_ADD;
                pending = true;
                highPriority = false;
            }
        } else if (growth > 0) {
            status = STATUS_COURSE_STRENGTHEN;
            pending = true;
            highPriority = true;
        } else if (growth == 0) {
            status = STATUS_BASIC_MATCH;
            pending = true;
            highPriority = false;
        } else {
            status = STATUS_COVERAGE_ENOUGH;
            pending = false;
            highPriority = false;
        }
        return new UpdatePromptVO(tag.sourceTagRef(), tag.tagName(), growth, status,
                suggestion(status), pending, highPriority);
    }

    private static Double clampGrowth(Double growth) {
        if (growth == null) {
            return null;
        }
        return Math.max(-GROWTH_STORAGE_LIMIT, Math.min(GROWTH_STORAGE_LIMIT, growth));
    }

    private static String suggestion(String status) {
        return switch (status) {
            case STATUS_PRIORITY_ADD -> "岗位需求上升且课程未覆盖，建议优先新增相关技能点";
            case STATUS_SUGGEST_ADD -> "课程未覆盖该技能，建议评估后补充课程内容";
            case STATUS_COURSE_STRENGTHEN -> "课程已覆盖但岗位需求上升，建议补强课程内容";
            case STATUS_BASIC_MATCH -> "课程已覆盖且需求平稳，建议保持并复核";
            case STATUS_COVERAGE_ENOUGH -> "课程覆盖充分，建议维持现状";
            default -> "上期无岗位数据导致增长率不可计算，建议持续观察";
        };
    }

    private static UpdateHintEntity toEntity(UpdatePromptVO prompt) {
        UpdateHintEntity entity = new UpdateHintEntity();
        entity.setStdTagRef(prompt.stdTagRef());
        entity.setSkillName(prompt.skillName());
        entity.setGrowthRate(prompt.growthRate());
        entity.setCourseCoverage(prompt.courseCoverage());
        entity.setSuggestionText(prompt.suggestionText());
        entity.setPendingUpdate(prompt.pendingUpdate());
        entity.setHighPriority(prompt.highPriority());
        return entity;
    }

    private static void validate(IndustryTagHeat tag) {
        if (tag == null || tag.sourceTagRef() == null || tag.sourceTagRef().isBlank()) {
            throw new IllegalStateException("技能热度同步源存在空标签引用");
        }
        if (tag.tagName() == null || tag.tagName().isBlank()) {
            throw new IllegalStateException("技能热度同步源缺少技能名称：" + tag.sourceTagRef());
        }
    }
}
