package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

/**
 * 标签映射与校正持久化（tag_mapping 只改映射，不改 job_tag 原文，INV-03）。
 * Implements: spec.md#REQ-08、AC-09、AC-10、INV-03；
 * db-design.md#TABLE-19、TABLE-21、TABLE-22、MapMethod、MapStatus。
 */
@Mapper
public interface TagMappingMapper {

    /** 未映射标签列表（映射状态显式 UNMAPPED，附带原始/抽取标签原文与来源）。 */
    @Select("SELECT tm.job_tag_id AS jobTagId, jt.job_id AS jobId, jt.tag_name AS tagName,"
            + " jt.tag_type AS tagType, jt.tag_source AS tagSource"
            + " FROM tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " WHERE tm.map_status = 'UNMAPPED' ORDER BY tm.job_tag_id ASC")
    List<UnmappedRow> findUnmapped();

    @Select("SELECT tm.job_tag_id AS jobTagId, tm.std_tag_id AS stdTagId,"
            + " tm.map_status AS mapStatus, tm.map_method AS mapMethod, jt.tag_name AS tagName"
            + " FROM tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " WHERE tm.job_tag_id = #{jobTagId}")
    MappingRow findMappingByJobTagId(@Param("jobTagId") long jobTagId);

    /** 人工校正：结果为准（MAPPED/MANUAL），记录校正人与校正时间。 */
    @Update("UPDATE tag_mapping SET std_tag_id = #{standardTagId}, map_status = 'MAPPED',"
            + " map_method = 'MANUAL', corrected_by = #{operator}, corrected_at = CURRENT_TIMESTAMP"
            + " WHERE job_tag_id = #{jobTagId}")
    int correctMapping(@Param("jobTagId") long jobTagId,
                       @Param("standardTagId") long standardTagId,
                       @Param("operator") String operator);

    /** 校正留痕（tag_change_log 的修改记录，payload_json 保留校正前后映射）。 */
    @Insert("INSERT INTO tag_change_log (change_type, tag_id, payload_json, operator)"
            + " VALUES ('修改', #{tagId}, #{payloadJson}, #{operator})")
    int insertCorrectionLog(@Param("tagId") long tagId, @Param("payloadJson") String payloadJson,
                            @Param("operator") String operator);

    /**
     * 本批次待映射标签（去重）：导入分析阶段 AI 自动映射的输入。
     * Implements: spec.md#REQ-08、AC-10；plan.md#3.2 /internal/ai/map-skill-tags。
     */
    @Select("<script>SELECT jt.tag_name AS tagName, jt.tag_type AS tagType"
            + " FROM tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " JOIN job_record jr ON jr.id = jt.job_id"
            + " WHERE jr.task_id = #{taskId} AND tm.map_status = 'UNMAPPED'"
            + " GROUP BY jt.tag_name, jt.tag_type ORDER BY MIN(tm.id) LIMIT #{limit}</script>")
    @ConstructorArgs({
            @Arg(column = "tagName", javaType = String.class),
            @Arg(column = "tagType", javaType = String.class)
    })
    List<UnmappedTagRow> findUnmappedTagsByTask(@Param("taskId") long taskId,
                                                @Param("limit") int limit);

    /** 启用中的标准标签候选（按标签类型过滤并限制数量，控制提示词体积）。 */
    @Select("<script>SELECT id, tag_name AS tagName, tag_code AS tagCode, tag_type AS tagType"
            + " FROM std_skill_tag WHERE status = 'ACTIVE' AND tag_type IN"
            + " <foreach collection='tagTypes' item='tagType' open='(' separator=',' close=')'>"
            + "#{tagType}</foreach> ORDER BY id LIMIT #{limit}</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "tagName", javaType = String.class),
            @Arg(column = "tagCode", javaType = String.class),
            @Arg(column = "tagType", javaType = String.class)
    })
    List<StdTagCandidateRow> listCandidateStdTags(@Param("tagTypes") List<String> tagTypes,
                                                  @Param("limit") int limit);

    /**
     * AI 自动映射落位：只更新 tag_mapping（MAPPED/AI），不改 job_tag 原文（INV-03）；
     * 仅处理仍为 UNMAPPED 的行，避免覆盖人工校正结果。
     */
    @Update("UPDATE tag_mapping tm JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " JOIN job_record jr ON jr.id = jt.job_id"
            + " SET tm.std_tag_id = #{stdTagId}, tm.map_status = 'MAPPED', tm.map_method = 'AI'"
            + " WHERE jr.task_id = #{taskId} AND jt.tag_name = #{tagName}"
            + " AND jt.tag_type = #{tagType} AND tm.map_status = 'UNMAPPED'")
    int markMappedByTask(@Param("taskId") long taskId, @Param("tagName") String tagName,
                         @Param("tagType") String tagType, @Param("stdTagId") long stdTagId);

    record UnmappedTagRow(String tagName, String tagType) {
    }

    record StdTagCandidateRow(Long id, String tagName, String tagCode, String tagType) {
    }

    record UnmappedRow(long jobTagId, long jobId, String tagName, String tagType,
                       String tagSource) {
    }

    record MappingRow(long jobTagId, Long stdTagId, String mapStatus, String mapMethod,
                      String tagName) {
    }
}
