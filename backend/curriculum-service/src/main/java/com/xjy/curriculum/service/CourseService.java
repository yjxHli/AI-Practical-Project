package com.xjy.curriculum.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseCatalog;
import com.xjy.curriculum.model.CourseChangeLogCommand;
import com.xjy.curriculum.model.CourseCommand;
import com.xjy.curriculum.model.CourseEntity;
import com.xjy.curriculum.model.CourseVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.curriculum.model.SyllabusUnit;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

/**
 * 课程维护：直接生效（无审批），生成课程变更记录；支持目录分组与名称/编码搜索。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/course-systems/{id}/courses`、`/courses/{cid}`。
 */
@Service
public class CourseService {

    static final String REF_TYPE_COURSE = "COURSE";
    static final String CHANGE_CREATE = "CREATE";
    static final String CHANGE_UPDATE = "UPDATE";

    private final CourseMapper courseMapper;
    private final CourseSystemMapper courseSystemMapper;
    private final ObjectMapper objectMapper;

    public CourseService(CourseMapper courseMapper, CourseSystemMapper courseSystemMapper,
                         ObjectMapper objectMapper) {
        this.courseMapper = courseMapper;
        this.courseSystemMapper = courseSystemMapper;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public CourseVO create(long systemId, CourseCommand command, String operator) {
        requireSystem(systemId);
        CourseCommand cmd = validate(command);
        if (courseMapper.findIdByCode(systemId, cmd.courseCode()) != null) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "课程编码已存在：" + cmd.courseCode());
        }
        CourseEntity entity = toEntity(systemId, cmd);
        courseMapper.insert(entity);
        if (entity.getId() == null) {
            throw new IllegalStateException("课程主键回填失败：" + cmd.courseCode());
        }
        recordChange(entity.getId(), CHANGE_CREATE,
                "新建课程：" + cmd.courseName() + "（" + cmd.courseCode() + "）", operator);
        return toView(entity.getId());
    }

    @Transactional
    public CourseVO update(long courseId, CourseCommand command, String operator) {
        CourseEntity existing = requireCourse(courseId);
        CourseCommand cmd = validate(command);
        Long sameCode = courseMapper.findIdByCode(existing.getCourseSystemId(), cmd.courseCode());
        if (sameCode != null && sameCode != courseId) {
            throw new ApiException(ErrorCode.CONFLICT, "课程编码已存在：" + cmd.courseCode());
        }
        CourseEntity entity = toEntity(existing.getCourseSystemId(), cmd);
        entity.setId(courseId);
        courseMapper.update(entity);
        recordChange(courseId, CHANGE_UPDATE,
                "维护课程：" + cmd.courseName() + "（" + cmd.courseCode() + "）", operator);
        return toView(courseId);
    }

    public PageVO<CourseVO> list(long systemId, String catalog, String keyword,
                                 int page, int size) {
        requireSystem(systemId);
        if (page < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "页码必须≥1: " + page);
        }
        if (size < 1 || size > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "每页条数必须在 1~100: " + size);
        }
        String catalogCode = blankToNull(catalog) == null
                ? null : CourseCatalog.fromCode(catalog.trim()).name();
        String search = blankToNull(keyword);
        long total = courseMapper.count(systemId, catalogCode, search);
        if (total == 0) {
            return new PageVO<>(List.of(), 0);
        }
        List<CourseVO> records = courseMapper.list(systemId, catalogCode, search,
                        (page - 1) * size, size).stream()
                .map(this::toView)
                .toList();
        return new PageVO<>(records, total);
    }

    public CourseVO get(long courseId) {
        return toView(requireCourse(courseId));
    }

    private void requireSystem(long systemId) {
        if (courseSystemMapper.findById(systemId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: " + systemId);
        }
    }

    private CourseEntity requireCourse(long courseId) {
        CourseEntity entity = courseMapper.findById(courseId);
        if (entity == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
        return entity;
    }

    private CourseVO toView(long courseId) {
        return toView(requireCourse(courseId));
    }

    private CourseVO toView(CourseEntity entity) {
        CourseCatalog catalog = CourseCatalog.fromCode(entity.getCatalog());
        return new CourseVO(entity.getId(), entity.getCourseSystemId(), entity.getCourseName(),
                entity.getCourseCode(), entity.getCatalog(), catalog.getLabel(),
                entity.getSemester(), entity.getCredits(), entity.getHours(), entity.getOwner(),
                entity.getPositioningGoal(), parseSyllabus(entity.getSyllabusJson()));
    }

    private CourseEntity toEntity(long systemId, CourseCommand cmd) {
        CourseEntity entity = new CourseEntity();
        entity.setCourseSystemId(systemId);
        entity.setCourseName(cmd.courseName());
        entity.setCourseCode(cmd.courseCode());
        entity.setCatalog(cmd.catalog());
        entity.setSemester(cmd.semester());
        entity.setCredits(cmd.credits());
        entity.setHours(cmd.hours());
        entity.setOwner(cmd.owner());
        entity.setPositioningGoal(cmd.positioningGoal());
        entity.setSyllabusJson(writeSyllabus(cmd.syllabus()));
        return entity;
    }

    private void recordChange(long id, String changeType, String summary, String operator) {
        courseSystemMapper.insertChangeLog(new CourseChangeLogCommand(
                REF_TYPE_COURSE, id, changeType, summary, operator(operator)));
    }

    private List<SyllabusUnit> parseSyllabus(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<SyllabusUnit>>() {
            });
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "课程大纲解析失败：" + ex.getOriginalMessage());
        }
    }

    private String writeSyllabus(List<SyllabusUnit> syllabus) {
        if (syllabus == null || syllabus.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(syllabus);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR,
                    "课程大纲序列化失败：" + ex.getOriginalMessage());
        }
    }

    /** 名称/编码/目录必填；学分、学时为非负数（AC-22）。 */
    private static CourseCommand validate(CourseCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "课程参数不能为空");
        }
        String name = requireText(command.courseName(), "课程名称");
        String code = requireText(command.courseCode(), "课程编码");
        String catalog = requireText(command.catalog(), "课程目录");
        CourseCatalog.fromCode(catalog);
        if (command.credits() != null && command.credits().compareTo(BigDecimal.ZERO) < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "学分不能为负数");
        }
        if (command.hours() != null && command.hours() < 0) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "学时不能为负数");
        }
        return new CourseCommand(name, code, catalog, blankToNull(command.semester()),
                command.credits(), command.hours(), blankToNull(command.owner()),
                blankToNull(command.positioningGoal()), command.syllabus());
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

    private static String operator(String operator) {
        String text = blankToNull(operator);
        return text == null ? "system" : text;
    }
}
