package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseAttachmentEntity;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 课程附件元数据持久化（TABLE-47）。
 * Implements: spec.md#REQ-27、AC-32；db-design.md#TABLE-47、INDEX-44。
 */
@Mapper
public interface CourseAttachmentMapper {

    @Insert("INSERT INTO course_attachment (course_id, original_name, stored_name, stored_path,"
            + " file_size, uploaded_at) VALUES (#{courseId}, #{originalName}, #{storedName},"
            + " #{storedPath}, #{fileSize}, #{uploadedAt})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CourseAttachmentEntity entity);

    @Select("SELECT id, course_id, original_name, stored_name, stored_path, file_size, uploaded_at"
            + " FROM course_attachment WHERE course_id = #{courseId}"
            + " ORDER BY uploaded_at DESC, id DESC")
    List<CourseAttachmentEntity> listByCourse(@Param("courseId") long courseId);

    @Select("SELECT id, course_id, original_name, stored_name, stored_path, file_size, uploaded_at"
            + " FROM course_attachment WHERE id = #{id}")
    CourseAttachmentEntity findById(@Param("id") long id);
}
