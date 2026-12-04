package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.CourseSkillPointTagRow;
import java.util.List;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

/**
 * 课程侧技能快照查询（TABLE-34 skill_point、TABLE-37 skill_point_tag_link、TABLE-35 tag_sync）。
 * 标识口径=tag_sync(tag_kind=STD).source_tag_ref → data_db.std_skill_tag.id（LR-03），跨库无 Join。
 * Implements: plan.md#3.2 `/internal/course/skill-snapshot`、`/internal/course/skill-points`；
 * spec.md#REQ-15、AC-19、REQ-06、REQ-18。
 */
@Mapper
public interface CourseSkillSnapshotMapper {

    @Select("""
        SELECT DISTINCT CAST(t.source_tag_ref AS UNSIGNED)
        FROM skill_point_tag_link l
        JOIN tag_sync t ON t.id = l.tag_sync_id
        WHERE t.tag_kind = 'STD'
        """)
    List<Long> listCourseStandardTagIds();

    /** 课程技能点及其关联标签名称；一个技能点关联多个标签时返回多行。 */
    @Select("""
        SELECT sp.id AS skill_point_id, sp.course_id, c.course_name, sp.module_name,
               sp.point_name, t.tag_name
        FROM skill_point sp
        JOIN course c ON c.id = sp.course_id
        LEFT JOIN skill_point_tag_link l ON l.skill_point_id = sp.id
        LEFT JOIN tag_sync t ON t.id = l.tag_sync_id
        ORDER BY sp.course_id, sp.module_name, sp.skill_point_code, sp.id, t.id
        """)
    @ConstructorArgs({
            @Arg(column = "skill_point_id", javaType = Long.class),
            @Arg(column = "course_id", javaType = Long.class),
            @Arg(column = "course_name", javaType = String.class),
            @Arg(column = "module_name", javaType = String.class),
            @Arg(column = "point_name", javaType = String.class),
            @Arg(column = "tag_name", javaType = String.class)
    })
    List<CourseSkillPointTagRow> listCourseSkillPoints();
}
