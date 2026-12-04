package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

/**
 * 标签待处理事项持久化（tag_change_log 的 SUGGESTION 行）与低热度季度聚合。
 * Implements: spec.md#REQ-07；db-design.md#TABLE-22、CK-28、INDEX-33、PendingItemType。
 */
@Mapper
public interface TagPendingMapper {

    String SUGGESTION_COLUMNS = "id, change_type AS changeType, payload_json AS payloadJson,"
            + " item_status AS itemStatus";

    @Select("SELECT " + SUGGESTION_COLUMNS + " FROM tag_change_log"
            + " WHERE change_type = 'SUGGESTION' AND item_status = 'PENDING' ORDER BY id ASC")
    List<SuggestionRow> findPendingSuggestions();

    @Select("SELECT " + SUGGESTION_COLUMNS + " FROM tag_change_log WHERE id = #{id}")
    SuggestionRow findSuggestion(@Param("id") long id);

    @Update("UPDATE tag_change_log SET item_status = 'PROCESSED'"
            + " WHERE id = #{id} AND item_status = 'PENDING'")
    int markProcessed(@Param("id") long id);

    @Insert("INSERT INTO tag_change_log (change_type, payload_json, item_status, operator)"
            + " VALUES (#{changeType}, #{payloadJson}, #{itemStatus}, #{operator})")
    int insertSuggestion(@Param("changeType") String changeType,
                         @Param("payloadJson") String payloadJson,
                         @Param("itemStatus") String itemStatus,
                         @Param("operator") String operator);

    @Select("SELECT id FROM std_skill_tag WHERE status = 'ACTIVE' ORDER BY id ASC")
    List<Long> findActiveTagIds();

    /** 按 ID 批量取标签名称（待处理事项展示用）。 */
    @Select("<script>"
            + "SELECT id, tag_name AS tagName FROM std_skill_tag"
            + " WHERE id IN <foreach collection='ids' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "id", javaType = Long.class),
            @Arg(column = "tagName", javaType = String.class)
    })
    List<TagNameRow> findTagNames(@Param("ids") List<Long> ids);

    record TagNameRow(Long id, String tagName) {
    }

    /** 单个季度内各标签的需求频次/薪资（同比取去年同季度），用于低热度连续季度判定。 */
    @Select("<script>"
            + "SELECT st.id AS tagId,"
            + " COUNT(DISTINCT jr.id) AS relatedJobCount,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date &gt;= #{quarterStart}"
            + " AND jr.publish_date &lt; #{quarterEnd} THEN jr.id END) AS currentFreq,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date &gt;= #{previousStart}"
            + " AND jr.publish_date &lt; #{previousEnd} THEN jr.id END) AS prevFreq,"
            + " AVG(CASE WHEN jr.publish_date &gt;= #{quarterStart}"
            + " AND jr.publish_date &lt; #{quarterEnd} THEN jr.salary_std END) AS avgSalary"
            + " FROM std_skill_tag st"
            + " LEFT JOIN tag_mapping tm ON tm.std_tag_id = st.id AND tm.map_status = 'MAPPED'"
            + " LEFT JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + " LEFT JOIN job_record jr ON jr.id = jt.job_id AND jr.duplicate_flag = 0"
            + " AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + " WHERE st.id IN <foreach collection='tagIds' item='id' open='(' separator=',' close=')'>#{id}</foreach>"
            + " GROUP BY st.id"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "tagId", javaType = Long.class),
            @Arg(column = "relatedJobCount", javaType = long.class),
            @Arg(column = "currentFreq", javaType = long.class),
            @Arg(column = "prevFreq", javaType = long.class),
            @Arg(column = "avgSalary", javaType = Double.class)
    })
    List<SkillTagMapper.TagHeatStat> findQuarterHeatStats(@Param("tagIds") List<Long> tagIds,
                                                          @Param("quarterStart") LocalDate quarterStart,
                                                          @Param("quarterEnd") LocalDate quarterEnd,
                                                          @Param("previousStart") LocalDate previousStart,
                                                          @Param("previousEnd") LocalDate previousEnd);

    /** 单季度热度归一化基线：该季度标签最大频次与全岗位平均薪资。 */
    @Select("SELECT"
            + " COALESCE((SELECT MAX(t.freq) FROM ("
            + "   SELECT COUNT(DISTINCT jr.id) AS freq FROM std_skill_tag st"
            + "   JOIN tag_mapping tm ON tm.std_tag_id = st.id AND tm.map_status = 'MAPPED'"
            + "   JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + "   JOIN job_record jr ON jr.id = jt.job_id AND jr.duplicate_flag = 0"
            + "     AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + "     AND jr.publish_date &gt;= #{quarterStart} AND jr.publish_date &lt; #{quarterEnd}"
            + "   GROUP BY st.id) t), 0) AS maxFreq,"
            + " (SELECT AVG(jr.salary_std) FROM job_record jr WHERE jr.duplicate_flag = 0"
            + "   AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + "   AND jr.publish_date &gt;= #{quarterStart} AND jr.publish_date &lt; #{quarterEnd}"
            + "   AND jr.salary_std IS NOT NULL) AS overallAvgSalary")
    @ConstructorArgs({
            @Arg(column = "maxFreq", javaType = long.class),
            @Arg(column = "overallAvgSalary", javaType = Double.class)
    })
    SkillTagMapper.SkillHeatBaseline findQuarterBaseline(@Param("quarterStart") LocalDate quarterStart,
                                                         @Param("quarterEnd") LocalDate quarterEnd);

    record SuggestionRow(long id, String changeType, String payloadJson, String itemStatus) {
    }
}
