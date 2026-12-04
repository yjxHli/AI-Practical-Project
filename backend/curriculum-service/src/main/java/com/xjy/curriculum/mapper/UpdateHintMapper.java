package com.xjy.curriculum.mapper;

import com.xjy.curriculum.model.UpdateHintEntity;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 技能变化更新提示持久化（TABLE-40）。
 * 每次生成按最新热度快照全量重建，保证与源数据一致且无重复行。
 * Implements: spec.md#REQ-54、AC-54、ASM-16；db-design.md#TABLE-40。
 */
@Mapper
public interface UpdateHintMapper {

    @Delete("DELETE FROM update_hint")
    int deleteAll();

    @Insert("INSERT INTO update_hint (std_tag_ref, skill_name, growth_rate, course_coverage,"
            + " suggestion_text, is_pending_update, high_priority_flag)"
            + " VALUES (#{stdTagRef}, #{skillName}, #{growthRate}, #{courseCoverage},"
            + " #{suggestionText}, #{pendingUpdate}, #{highPriority})")
    int insert(UpdateHintEntity entity);

    /** 只读读取已持久化的更新提示（不触发重建），供 data-service 技能热度明细使用。 */
    @Select("SELECT std_tag_ref AS stdTagRef, skill_name AS skillName, growth_rate AS growthRate,"
            + " course_coverage AS courseCoverage, suggestion_text AS suggestionText,"
            + " is_pending_update AS pendingUpdate, high_priority_flag AS highPriority"
            + " FROM update_hint"
            + " ORDER BY high_priority_flag DESC, growth_rate DESC, skill_name ASC")
    List<UpdateHintEntity> selectAll();

    /** 按标签引用读取单条已存提示（更新提示转建议定位），不存在返回 null。 */
    @Select("SELECT std_tag_ref AS stdTagRef, skill_name AS skillName, growth_rate AS growthRate,"
            + " course_coverage AS courseCoverage, suggestion_text AS suggestionText,"
            + " is_pending_update AS pendingUpdate, high_priority_flag AS highPriority"
            + " FROM update_hint WHERE std_tag_ref = #{stdTagRef} LIMIT 1")
    UpdateHintEntity findByTagRef(@Param("stdTagRef") String stdTagRef);
}
