package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CourseChangeLogCommand;
import com.xjy.curriculum.model.CourseSystemCommand;
import com.xjy.curriculum.model.CourseSystemEntity;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.curriculum.model.PageVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 课程体系维护：新建默认空目录并生成版本变更记录；按学年+版本筛选；维护留痕。
 * Implements: spec.md#REQ-16、AC-21；plan.md#3.2 `/api/v1/course-systems`、db-design.md#TABLE-32/39。
 */
@Service
public class CourseSystemService {

    static final String REF_TYPE_SYSTEM = "SYSTEM";
    static final String CHANGE_CREATE = "CREATE";
    static final String CHANGE_UPDATE = "UPDATE";

    private final CourseSystemMapper courseSystemMapper;

    public CourseSystemService(CourseSystemMapper courseSystemMapper) {
        this.courseSystemMapper = courseSystemMapper;
    }

    @Transactional
    public CourseSystemVO create(CourseSystemCommand command, String operator) {
        CourseSystemCommand cmd = validate(command);
        if (courseSystemMapper.findIdByUnique(cmd.majorName(), cmd.academicYear(),
                cmd.versionNo()) != null) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "课程体系已存在：" + cmd.majorName() + " " + cmd.academicYear()
                            + " " + cmd.versionNo());
        }
        CourseSystemEntity entity = new CourseSystemEntity();
        entity.setMajorName(cmd.majorName());
        entity.setAcademicYear(cmd.academicYear());
        entity.setVersionNo(cmd.versionNo());
        entity.setRemark(cmd.remark());
        courseSystemMapper.insert(entity);
        if (entity.getId() == null) {
            throw new IllegalStateException("课程体系主键回填失败：" + cmd.majorName());
        }
        recordChange(entity.getId(), CHANGE_CREATE,
                "新建课程体系：" + cmd.majorName() + " " + cmd.academicYear() + " " + cmd.versionNo(),
                operator);
        return require(entity.getId());
    }

    @Transactional
    public CourseSystemVO update(long id, CourseSystemCommand command, String operator) {
        require(id);
        CourseSystemCommand cmd = validate(command);
        Long existing = courseSystemMapper.findIdByUnique(cmd.majorName(), cmd.academicYear(),
                cmd.versionNo());
        if (existing != null && existing != id) {
            throw new ApiException(ErrorCode.CONFLICT,
                    "课程体系已存在：" + cmd.majorName() + " " + cmd.academicYear()
                            + " " + cmd.versionNo());
        }
        CourseSystemEntity entity = new CourseSystemEntity();
        entity.setId(id);
        entity.setMajorName(cmd.majorName());
        entity.setAcademicYear(cmd.academicYear());
        entity.setVersionNo(cmd.versionNo());
        entity.setRemark(cmd.remark());
        courseSystemMapper.update(entity);
        recordChange(id, CHANGE_UPDATE,
                "维护课程体系：" + cmd.majorName() + " " + cmd.academicYear() + " " + cmd.versionNo(),
                operator);
        return require(id);
    }

    public PageVO<CourseSystemVO> list(String academicYear, String versionNo, int page, int size) {
        if (page < 1) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "页码必须≥1: " + page);
        }
        if (size < 1 || size > 100) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "每页条数必须在 1~100: " + size);
        }
        String year = blankToNull(academicYear);
        String version = blankToNull(versionNo);
        long total = courseSystemMapper.count(year, version);
        if (total == 0) {
            return new PageVO<>(List.of(), 0);
        }
        return new PageVO<>(
                courseSystemMapper.list(year, version, (page - 1) * size, size), total);
    }

    public CourseSystemVO get(long id) {
        return require(id);
    }

    private CourseSystemVO require(long id) {
        CourseSystemVO view = courseSystemMapper.findById(id);
        if (view == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: " + id);
        }
        return view;
    }

    private void recordChange(long id, String changeType, String summary, String operator) {
        courseSystemMapper.insertChangeLog(new CourseChangeLogCommand(
                REF_TYPE_SYSTEM, id, changeType, summary, operator(operator)));
    }

    /** 专业名称、学年、版本号必填（AC-21）；去除首尾空格。 */
    private static CourseSystemCommand validate(CourseSystemCommand command) {
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "课程体系参数不能为空");
        }
        String majorName = requireText(command.majorName(), "专业名称");
        String academicYear = requireText(command.academicYear(), "学年");
        String versionNo = requireText(command.versionNo(), "版本号");
        return new CourseSystemCommand(majorName, academicYear, versionNo,
                blankToNull(command.remark()));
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
