package com.xjy.data.service;

import com.xjy.data.mapper.SuggestionMapper;
import com.xjy.data.model.CourseUpdateSuggestionCmd;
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
import java.util.Locale;

/**
 * 课程更新提示转建议：把课程侧已存更新提示生成一条"课程内容"类专业调整建议，
 * 进入建议清单与评审流；仅写建议表，不修改任何课程数据（INV-05）。
 * 编号 ADJ-yyyyMMdd-NNN；优先级按提示高优先级标记映射高/中；必填缺失显式 400。
 * Implements: spec.md#REQ-54、AC-54、INV-05；plan.md#3.2 `/internal/data/suggestions/from-course-update`（v3.42.0）。
 */
@Service
public class CourseUpdateSuggestionService {

    static final String TYPE_COURSE_CONTENT = "COURSE_CONTENT";
    static final String STATUS_PENDING = "PENDING";
    static final String SOURCE_COURSE_UPDATE = "COURSE_UPDATE";
    static final String PRIORITY_HIGH = "高";
    static final String PRIORITY_MEDIUM = "中";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.BASIC_ISO_DATE;

    private final SuggestionMapper suggestionMapper;
    private final SuggestionItemAssembler assembler;
    private final Clock clock;

    public CourseUpdateSuggestionService(SuggestionMapper suggestionMapper,
                                         SuggestionItemAssembler assembler, Clock clock) {
        this.suggestionMapper = suggestionMapper;
        this.assembler = assembler;
        this.clock = clock;
    }

    @Transactional
    public SuggestionItemVO create(CourseUpdateSuggestionCmd command) {
        CourseUpdateSuggestionCmd cmd = validate(command);
        String prefix = "ADJ-" + LocalDate.now(clock).format(DATE_FORMAT) + "-";
        SuggestionEntity entity = new SuggestionEntity();
        entity.setSuggestionCode(prefix + String.format("%03d",
                suggestionMapper.countByCodePrefix(prefix) + 1));
        entity.setSuggestionType(TYPE_COURSE_CONTENT);
        entity.setPriority(cmd.highPriority() ? PRIORITY_HIGH : PRIORITY_MEDIUM);
        entity.setDescription("课程内容更新（" + cmd.skillName() + "）：" + cmd.suggestionText());
        entity.setDataTagsJson(assembler.toDataTagsJson(List.of(cmd.skillName())));
        entity.setEvidenceSource(evidence(cmd));
        entity.setStatus(STATUS_PENDING);
        entity.setSourceType(SOURCE_COURSE_UPDATE);
        entity.setVersion(1);
        suggestionMapper.insert(entity);
        return assembler.toItem(entity, entity.getStatus(), entity.getVersion());
    }

    private static String evidence(CourseUpdateSuggestionCmd cmd) {
        String growth = cmd.growthRate() == null
                ? "，增长率不可计算"
                : "，增长率 " + String.format(Locale.ROOT, "%.1f", cmd.growthRate()) + "%";
        return "课程更新提示：" + cmd.skillName() + "（课程覆盖：" + cmd.courseCoverage() + growth + "）";
    }

    private static CourseUpdateSuggestionCmd validate(CourseUpdateSuggestionCmd command) {
        if (command == null) {
            throw invalid("课程更新提示不能为空");
        }
        return new CourseUpdateSuggestionCmd(
                requireText(command.stdTagRef(), "标签引用"),
                requireText(command.skillName(), "技能名称"),
                command.growthRate(),
                requireText(command.courseCoverage(), "课程覆盖情况"),
                requireText(command.suggestionText(), "更新建议"),
                command.highPriority());
    }

    private static String requireText(String value, String label) {
        if (value == null || value.isBlank()) {
            throw invalid(label + "不能为空");
        }
        return value.trim();
    }

    private static ApiException invalid(String message) {
        return new ApiException(ErrorCode.PARAM_INVALID, message);
    }
}
