package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseUpdateTaskVO;
import java.util.List;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 课程更新任务持久化（course_update_task）。
 * Implements: spec.md#REQ-17、AC-22；plan.md#3.2 `/courses/{id}/update-tasks`。
 */
@Mapper
public interface CourseUpdateTaskMapper {

    @Insert("INSERT INTO course_update_task (course_id, update_type, due_date, description, status)"
            + " VALUES (#{courseId}, #{updateType}, #{dueDate}, #{description}, 'PENDING')")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CourseUpdateTaskVO task);

    @Select("SELECT id, course_id AS courseId, update_type AS updateType,"
            + " due_date AS dueDate, description, status, created_at AS createdAt"
            + " FROM course_update_task WHERE id = #{id}")
    CourseUpdateTaskVO findById(@Param("id") long id);

    @Select("SELECT id, course_id AS courseId, update_type AS updateType,"
            + " due_date AS dueDate, description, status, created_at AS createdAt"
            + " FROM course_update_task WHERE course_id = #{courseId}"
            + " ORDER BY created_at DESC, id DESC")
    List<CourseUpdateTaskVO> listByCourse(@Param("courseId") long courseId);
}
