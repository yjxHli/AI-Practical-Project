package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseMapper;
import com.xjy.curriculum.mapper.CourseUpdateTaskMapper;
import com.xjy.curriculum.model.CourseUpdateTaskCommand;
import com.xjy.curriculum.model.CourseUpdateTaskVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 课程更新任务：课程存在校验、更新类型枚举校验、说明必填；写入后可查询任务列表。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{id}/update-tasks`。
 */
@Service
public class CourseUpdateTaskService {

    private static final Set<String> UPDATE_TYPES =
            Set.of("课程内容更新", "技能点更新", "实践项目更新");

    private final CourseUpdateTaskMapper taskMapper;
    private final CourseMapper courseMapper;

    public CourseUpdateTaskService(CourseUpdateTaskMapper taskMapper, CourseMapper courseMapper) {
        this.taskMapper = taskMapper;
        this.courseMapper = courseMapper;
    }

    @Transactional
    public CourseUpdateTaskVO create(long courseId, CourseUpdateTaskCommand command) {
        if (courseMapper.findById(courseId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
        if (command == null) {
            throw new ApiException(ErrorCode.PARAM_INVALID, "更新任务参数不能为空");
        }
        String type = requireText(command.updateType(), "更新类型");
        if (!UPDATE_TYPES.contains(type)) {
            throw new ApiException(ErrorCode.PARAM_INVALID,
                    "更新类型不支持: " + type);
        }
        String description = requireText(command.description(), "更新说明");
        CourseUpdateTaskVO task = new CourseUpdateTaskVO();
        task.setCourseId(courseId);
        task.setUpdateType(type);
        task.setDueDate(command.dueDate());
        task.setDescription(description);
        taskMapper.insert(task);
        if (task.getId() == null) {
            throw new IllegalStateException("课程更新任务主键回填失败");
        }
        return taskMapper.findById(task.getId());
    }

    public List<CourseUpdateTaskVO> list(long courseId) {
        if (courseMapper.findById(courseId) == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程不存在: " + courseId);
        }
        return taskMapper.listByCourse(courseId);
    }

    private static String requireText(String value, String label) {
        if (value == null || value.trim().isEmpty()) {
            throw new ApiException(ErrorCode.PARAM_INVALID, label + "不能为空");
        }
        return value.trim();
    }
}
