package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 标签体系概览（各分类项数）与变更版本记录只读查询。
 * Implements: spec.md#REQ-07；plan.md#3.2 /api/v1/skill-tags/overview、/{id}/versions；
 * db-design.md#TABLE-20、TABLE-22。
 */
@Mapper
public interface TagOverviewMapper {

    @Select("SELECT category AS category, COUNT(*) AS tagCount FROM std_skill_tag"
            + " GROUP BY category ORDER BY category ASC")
    List<CategoryCountRow> countByCategory();

    /** 标签相关变更记录：作为变更对象（tag_id）或作为被合并来源（merged_from_tag_id）。 */
    @Select("SELECT id, change_type AS changeType, merged_from_tag_id AS mergedFromTagId,"
            + " merged_to_tag_id AS mergedToTagId, payload_json AS payloadJson, operator,"
            + " created_at AS createdAt"
            + " FROM tag_change_log WHERE tag_id = #{tagId} OR merged_from_tag_id = #{tagId}"
            + " ORDER BY id DESC")
    List<VersionRow> findVersions(@Param("tagId") long tagId);

    record CategoryCountRow(String category, long tagCount) {
    }

    record VersionRow(long id, String changeType, Long mergedFromTagId, Long mergedToTagId,
                      String payloadJson, String operator, LocalDateTime createdAt) {
    }
}
