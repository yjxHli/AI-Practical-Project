package com.xjy.data.service;

import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.SuggestionEntity;
import com.xjy.data.model.SuggestionItemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Set;

/**
 * 关联洞察转建议：解析矩阵洞察编号（PAIR/COURSE/WEAK），生成一条知识技能点建议写入建议表，
 * 进入建议清单与评审流（评审流为展示性信息，无需额外写入）；无数据/非法编号显式 400。
 * Implements: spec.md#REQ-44、AC-45；plan.md#3.2 `/api/v1/analysis/insights/{id}/to-suggestion`（v3.38.0）。
 */
@Service
public class InsightSuggestionService {

    static final String TYPE_SKILL_POINT = "SKILL_POINT";
    static final String STATUS_PENDING = "PENDING";
    static final String SOURCE_INSIGHT = "INSIGHT";
    static final String PRIORITY_HIGH = "高";
    static final String PRIORITY_MEDIUM = "中";
    static final String PRIORITY_LOW = "低";

    private static final String PREFIX_PAIR = "PAIR-";
    private static final String PREFIX_COURSE = "COURSE-";
    private static final String PREFIX_WEAK = "WEAK-";
    private static final Set<String> NO_DATA_IDS = Set.of(
            "PAIR-NONE", "COURSE-NONE", "WEAK-NONE", "COURSE-UNAVAILABLE");
    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final SuggestionMapper suggestionMapper;
    private final SkillTagMapper skillTagMapper;
    private final SuggestionItemAssembler assembler;
    private final Clock clock;

    public InsightSuggestionService(SuggestionMapper suggestionMapper,
                                    SkillTagMapper skillTagMapper,
                                    SuggestionItemAssembler assembler,
                                    Clock clock) {
        this.suggestionMapper = suggestionMapper;
        this.skillTagMapper = skillTagMapper;
        this.assembler = assembler;
        this.clock = clock;
    }

    @Transactional
    public SuggestionItemVO toSuggestion(String insightId) {
        InsightDraft draft = resolve(insightId);
        String prefix = "ADJ-" + LocalDate.now(clock).format(DATE_FORMAT) + "-";
        SuggestionEntity entity = new SuggestionEntity();
        entity.setSuggestionCode(prefix + String.format("%03d",
                suggestionMapper.countByCodePrefix(prefix) + 1));
        entity.setSuggestionType(TYPE_SKILL_POINT);
        entity.setPriority(draft.priority());
        entity.setDescription(draft.description());
        entity.setDataTagsJson(assembler.toDataTagsJson(draft.dataTags()));
        entity.setEvidenceSource(draft.evidenceSource());
        entity.setStatus(STATUS_PENDING);
        entity.setSourceType(SOURCE_INSIGHT);
        entity.setVersion(1);
        suggestionMapper.insert(entity);
        return assembler.toItem(entity, entity.getStatus(), entity.getVersion());
    }

    private InsightDraft resolve(String rawId) {
        String id = rawId == null ? "" : rawId.trim();
        if (id.isEmpty()) {
            throw invalid("洞察编号不能为空");
        }
        if (NO_DATA_IDS.contains(id)) {
            throw invalid("洞察无可用数据，无法转为建议: " + id);
        }
        if (id.startsWith(PREFIX_PAIR)) {
            return pairDraft(id);
        }
        if (id.startsWith(PREFIX_COURSE)) {
            return courseDraft(id);
        }
        if (id.startsWith(PREFIX_WEAK)) {
            return weakDraft(id);
        }
        throw invalid("无法识别的洞察编号: " + id);
    }

    /** PAIR-<tagId1>-<tagId2>：最强技能组合洞察。 */
    private InsightDraft pairDraft(String id) {
        String[] parts = id.substring(PREFIX_PAIR.length()).split("-");
        if (parts.length != 2) {
            throw invalid("无法识别的洞察编号: " + id);
        }
        String nameA = tagName(parseTagId(parts[0], id), id);
        String nameB = tagName(parseTagId(parts[1], id), id);
        String title = nameA + " + " + nameB;
        return new InsightDraft(PRIORITY_HIGH,
                "新增知识技能点组合「" + title + "」：两者在岗位中共同出现，建议纳入课程知识技能点建设",
                List.of(nameA, nameB),
                "岗位与技能分析-最强技能组合：" + title);
    }

    /** COURSE-<技能名>：课程联动优化洞察。 */
    private static InsightDraft courseDraft(String id) {
        String name = id.substring(PREFIX_COURSE.length()).trim();
        if (name.isEmpty()) {
            throw invalid("无法识别的洞察编号: " + id);
        }
        return new InsightDraft(PRIORITY_MEDIUM,
                "课程联动优化：「" + name + "」建议优先新增或增补，纳入课程知识技能点建设",
                List.of(name),
                "岗位与技能分析-课程联动优化：" + name);
    }

    /** WEAK-<tagId>：弱关联提示洞察。 */
    private InsightDraft weakDraft(String id) {
        long tagId = parseTagId(id.substring(PREFIX_WEAK.length()), id);
        String name = tagName(tagId, id);
        return new InsightDraft(PRIORITY_LOW,
                "复核知识技能点「" + name + "」的标签映射与岗位关联，必要时调整课程知识点设置",
                List.of(name),
                "岗位与技能分析-弱关联提示：" + name);
    }

    private static long parseTagId(String value, String id) {
        try {
            long tagId = Long.parseLong(value.trim());
            if (tagId <= 0) {
                throw new NumberFormatException();
            }
            return tagId;
        } catch (NumberFormatException ex) {
            throw invalid("无法识别的洞察编号: " + id);
        }
    }

    private String tagName(long tagId, String id) {
        SkillTagEntity tag = skillTagMapper.findById(tagId);
        if (tag == null || tag.getTagName() == null || tag.getTagName().isBlank()) {
            throw invalid("洞察涉及的技能标签不存在: " + tagId);
        }
        return tag.getTagName();
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.PARAM_INVALID, message);
    }

    private record InsightDraft(String priority, String description, List<String> dataTags,
                                String evidenceSource) {
    }
}
