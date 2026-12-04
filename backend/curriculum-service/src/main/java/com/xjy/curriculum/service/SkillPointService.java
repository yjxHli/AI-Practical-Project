package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.SkillPointMapper;
import com.xjy.curriculum.model.BloomLevel;
import com.xjy.curriculum.model.SkillPointCommand;
import com.xjy.curriculum.model.SkillPointEntity;
import com.xjy.curriculum.model.SkillPointVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 知识技能点维护：编码/名称必填，布鲁姆层级校准，关联多个技能标签；
 * 写入 skill_point_tag_link 即完成知识图谱对齐（C-12），可被专业调整建议分析引用。
 * Implements: spec.md#REQ-18、AC-23；plan.md#3.2 `/courses/{cid}/skill-points`、`/skill-points/{sid}`。
 */
@Service
public class SkillPointService {

    private final SkillPointMapper skillPointMapper;
    private final CourseMapper courseMapper;

    public SkillPointService(SkillPointMapper skillPointMapper, CourseMapper courseMapper) {
        this.skillPointMapper = skillPointMapper;
        this.courseMapper = courseMapper;
    }

    @Transactional
    public SkillPointVO create(long courseId, SkillPointCommand command) {
        requireCourse(courseId);
        SkillPointCommand cmd = validate(command);
        if (skillPointMapper.findIdByCode(courseId, cmd.skillPointCode()) != null) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "技能点编码已存在：" + cmd.skillPointCode());
        }
        SkillPointEntity entity = toEntity(courseId, cmd);
        skillPointMapper.insert(entity);
        if (entity.getId() == null) {
            throw new IllegalStateException("技能点主键回填失败：" + cmd.skillPointCode());
        }
        linkTags(entity.getId(), cmd.tagSyncIds());
        return toView(requireSkillPoint(entity.getId()));
    }

    @Transactional
    public SkillPointVO update(long skillPointId, SkillPointCommand command) {
        SkillPointEntity existing = requireSkillPoint(skillPointId);
        SkillPointCommand cmd = validate(command);
        Long sameCode = skillPointMapper.findIdByCode(existing.getCourseId(),
                cmd.skillPointCode());
        if (sameCode != null && sameCode != skillPointId) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "技能点编码已存在：" + cmd.skillPointCode());
        }
        SkillPointEntity entity = toEntity(existing.getCourseId(), cmd);
        entity.setId(skillPointId);
        skillPointMapper.update(entity);
        skillPointMapper.deleteTagLinks(skillPointId);
        linkTags(skillPointId, cmd.tagSyncIds());
        return toView(requireSkillPoint(skillPointId));
    }

    public List<SkillPointVO> list(long courseId) {
        requireCourse(courseId);
        List<SkillPointVO> views = new ArrayList<>();
        for (SkillPointEntity entity : skillPointMapper.listByCourse(courseId)) {
            views.add(toView(entity));
        }
        return views;
    }

    private void linkTags(long skillPointId, List<Long> tagSyncIds) {
        for (Long tagSyncId : tagSyncIds) {
            skillPointMapper.insertTagLink(skillPointId, tagSyncId);
        }
    }

    private void requireCourse(long courseId) {
        if (courseMapper.findById(courseId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
    }

    private SkillPointEntity requireSkillPoint(long skillPointId) {
        SkillPointEntity entity = skillPointMapper.findById(skillPointId);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "技能点不存在: " + skillPointId);
        }
        return entity;
    }

    private SkillPointVO toView(SkillPointEntity entity) {
        String bloomLevel = entity.getBloomLevel();
        String bloomLabel = bloomLevel == null ? null : BloomLevel.fromCode(bloomLevel).getLabel();
        return new SkillPointVO(entity.getId(), entity.getCourseId(),
                entity.getSkillPointCode(), entity.getModuleName(), entity.getPointName(),
                entity.getAbilityGoal(), bloomLevel, bloomLabel,
                skillPointMapper.findTagSyncIds(entity.getId()),
                skillPointMapper.findTags(entity.getId()));
    }

    private static SkillPointEntity toEntity(long courseId, SkillPointCommand cmd) {
        SkillPointEntity entity = new SkillPointEntity();
        entity.setCourseId(courseId);
        entity.setSkillPointCode(cmd.skillPointCode());
        entity.setModuleName(cmd.moduleName());
        entity.setPointName(cmd.pointName());
        entity.setAbilityGoal(cmd.abilityGoal());
        entity.setBloomLevel(cmd.bloomLevel());
        return entity;
    }

    /** 编码/名称必填；布鲁姆层级合法；关联标签去重且必须已同步存在（AC-23）。 */
    private SkillPointCommand validate(SkillPointCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "技能点参数不能为空");
        }
        String code = requireText(command.skillPointCode(), "技能点编码");
        String name = requireText(command.pointName(), "技能点名称");
        String bloom = blankToNull(command.bloomLevel());
        if (bloom != null) {
            bloom = BloomLevel.fromCode(bloom).name();
        }
        List<Long> tagIds = distinctTags(command.tagSyncIds());
        if (!tagIds.isEmpty()
                && skillPointMapper.countTagSyncByIds(tagIds) != tagIds.size()) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "存在未同步的技能标签，无法建立知识图谱关联");
        }
        return new SkillPointCommand(code, blankToNull(command.moduleName()), name,
                blankToNull(command.abilityGoal()), bloom, tagIds);
    }

    private static List<Long> distinctTags(List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return List.of();
        }
        Set<Long> distinct = new LinkedHashSet<>();
        for (Long tagId : tagIds) {
            if (tagId == null) {
                throw new ApiException(ErrorCode.PARAM_INVALID, "技能标签 ID 不能为空");
            }
            distinct.add(tagId);
        }
        return List.copyOf(distinct);
    }

    private static String requireText(String value, String label) {
        String text = blankToNull(value);
        if (text == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
        return text;
    }

    private static String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
