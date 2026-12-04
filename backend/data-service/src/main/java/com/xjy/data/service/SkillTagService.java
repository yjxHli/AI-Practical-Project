package com.xjy.data.service;

import com.xjy.data.mapper.SkillTagMapper;
import com.xjy.data.model.PageVO;
import com.xjy.data.model.SkillTagCommand;
import com.xjy.data.model.SkillTagEntity;
import com.xjy.data.model.SkillTagVO;
import com.xjy.data.mq.TagChangedPublisher;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 标准技能标签维护：列表搜索筛选、新增/修改即刻生效（无审核流程）、类型与独立分类两维度、启用/停用。
 * 列表热度指数与同比复用 {@link SkillHeatCalculator}，与看板技能热度同口径（ASM-10）。
 * Implements: spec.md#REQ-07、AC-08、ASM-10；plan.md#3.2 /api/v1/skill-tags；db-design.md#TABLE-20、CK-08。
 */
@Service
public class SkillTagService {

    private static final Set<String> TAG_TYPES = Set.of("技能", "工具", "工程能力");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final String DEFAULT_STATUS = "ACTIVE";

    private final SkillTagMapper skillTagMapper;
    private final SkillHeatCalculator skillHeatCalculator;
    private final TagChangedPublisher tagChangedPublisher;
    private final Clock clock;

    public SkillTagService(SkillTagMapper skillTagMapper, SkillHeatCalculator skillHeatCalculator,
                           TagChangedPublisher tagChangedPublisher, Clock clock) {
        this.skillTagMapper = skillTagMapper;
        this.skillHeatCalculator = skillHeatCalculator;
        this.tagChangedPublisher = tagChangedPublisher;
        this.clock = clock;
    }

    public PageVO<SkillTagVO> list(String keyword, String category, String status, String tagType,
                                   int page, int pageSize) {
        if (page < 1 || pageSize < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "分页参数非法：page=" + page + "，pageSize=" + pageSize);
        }
        String normalizedKeyword = trimToNull(keyword);
        String normalizedCategory = trimToNull(category);
        String normalizedStatus = normalizeStatus(status);
        String normalizedType = normalizeTagType(tagType);

        long total = skillTagMapper.count(normalizedKeyword, normalizedCategory,
                normalizedStatus, normalizedType);
        if (total == 0) {
            return new PageVO<>(List.of(), 0);
        }
        List<SkillTagEntity> tags = skillTagMapper.page(normalizedKeyword, normalizedCategory,
                normalizedStatus, normalizedType, pageSize, (page - 1) * pageSize);
        return new PageVO<>(toViews(tags), total);
    }

    public SkillTagVO create(SkillTagCommand command) {
        validate(command);
        String tagCode = command.tagCode().trim();
        if (skillTagMapper.findIdByCode(tagCode) != null) {
            throw new ApiException(ErrorCode.CONFLICT, "标签编码已存在：" + tagCode);
        }
        SkillTagEntity entity = new SkillTagEntity();
        apply(entity, command, DEFAULT_STATUS);
        skillTagMapper.insert(entity);
        return toVO(entity, null, null);
    }

    public SkillTagVO update(long id, SkillTagCommand command) {
        validate(command);
        SkillTagEntity entity = skillTagMapper.findById(id);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "技能标签不存在: " + id);
        }
        String tagCode = command.tagCode().trim();
        Long ownerId = skillTagMapper.findIdByCode(tagCode);
        if (ownerId != null && ownerId != id) {
            throw new ApiException(ErrorCode.CONFLICT, "标签编码已存在：" + tagCode);
        }
        apply(entity, command, entity.getStatus());
        skillTagMapper.update(entity);
        tagChangedPublisher.publishModified(id);
        return toVO(entity, null, null);
    }

    private List<SkillTagVO> toViews(List<SkillTagEntity> tags) {
        if (tags.isEmpty()) {
            return List.of();
        }
        LocalDate today = LocalDate.now(clock);
        LocalDate currentStart = today.minusYears(1);
        LocalDate previousStart = today.minusYears(2);
        List<Long> tagIds = tags.stream().map(SkillTagEntity::getId).toList();
        Map<Long, SkillTagMapper.TagHeatStat> stats = skillTagMapper
                .findHeatStats(tagIds, currentStart, previousStart).stream()
                .collect(Collectors.toMap(SkillTagMapper.TagHeatStat::tagId, Function.identity()));
        SkillTagMapper.SkillHeatBaseline baseline = skillTagMapper.findBaseline(currentStart);
        return tags.stream()
                .map(tag -> toVO(tag, stats.get(tag.getId()), baseline))
                .toList();
    }

    private SkillTagVO toVO(SkillTagEntity tag, SkillTagMapper.TagHeatStat stat,
                            SkillTagMapper.SkillHeatBaseline baseline) {
        long relatedJobCount = stat == null ? 0 : stat.relatedJobCount();
        long currentFreq = stat == null ? 0 : stat.currentFreq();
        long previousFreq = stat == null ? 0 : stat.prevFreq();
        Double tagAvgSalary = stat == null ? null : stat.avgSalary();
        long maxFreq = baseline == null ? 0 : baseline.maxFreq();
        Double overallAvgSalary = baseline == null ? null : baseline.overallAvgSalary();
        SkillHeatCalculator.Heat heat = skillHeatCalculator.compute(
                currentFreq, previousFreq, tagAvgSalary, maxFreq, overallAvgSalary);
        // 当期窗口无任何岗位数据时，同比没有有效基数，显式返回 null（前端显示“无法计算”）。
        boolean currentDataAvailable = baseline != null && baseline.currentJobCount() > 0;
        Double yoy = currentDataAvailable ? heat.yoy() : null;
        return new SkillTagVO(tag.getId(), tag.getTagCode(), tag.getTagName(), tag.getTagType(),
                tag.getCategory(), relatedJobCount, heat.heatIndex(), yoy, tag.getStatus());
    }

    private void validate(SkillTagCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "技能标签不能为空");
        }
        if (!hasText(command.tagCode())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "标签编码不能为空");
        }
        if (!hasText(command.tagName())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "标签名称不能为空");
        }
        if (!hasText(command.tagType()) || !TAG_TYPES.contains(command.tagType().trim())) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "标签类型仅支持 技能/工具/工程能力：" + command.tagType());
        }
        if (!hasText(command.category())) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "独立分类不能为空");
        }
        if (hasText(command.status())
                && !STATUSES.contains(command.status().trim().toUpperCase(Locale.ROOT))) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "标签状态仅支持 ACTIVE/DISABLED：" + command.status());
        }
    }

    private static void apply(SkillTagEntity entity, SkillTagCommand command, String fallbackStatus) {
        entity.setTagCode(command.tagCode().trim());
        entity.setTagName(command.tagName().trim());
        entity.setTagType(command.tagType().trim());
        entity.setCategory(command.category().trim());
        entity.setStatus(hasText(command.status())
                ? command.status().trim().toUpperCase(Locale.ROOT) : fallbackStatus);
    }

    private static String normalizeTagType(String tagType) {
        String normalized = trimToNull(tagType);
        if (normalized != null && !TAG_TYPES.contains(normalized)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "标签类型仅支持 技能/工具/工程能力：" + tagType);
        }
        return normalized;
    }

    private static String normalizeStatus(String status) {
        String normalized = trimToNull(status);
        if (normalized == null) {
            return null;
        }
        String upper = normalized.toUpperCase(Locale.ROOT);
        if (!STATUSES.contains(upper)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "标签状态仅支持 ACTIVE/DISABLED：" + status);
        }
        return upper;
    }

    private static String trimToNull(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim();
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
