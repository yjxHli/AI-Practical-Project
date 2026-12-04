package com.xjy.data.mapper;

import com.xjy.data.model.SkillTagEntity;
import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDate;
import java.util.List;

/**
 * 标准技能标签持久化与热度聚合（TABLE-20 std_skill_tag、TABLE-19 job_tag、TABLE-21 tag_mapping）。
 * 热度口径与看板技能热度一致：需求频次 + 薪资溢价 + 需求增速（ASM-10）。
 * Implements: spec.md#REQ-07、AC-08、ASM-10；db-design.md#TABLE-20、TABLE-19、TABLE-21。
 */
@Mapper
public interface SkillTagMapper {

    String COLUMNS = "id, tag_code AS tagCode, tag_name AS tagName, tag_type AS tagType,"
            + " category, status";

    String FILTERS = "<where>"
            + "<if test='keyword != null'> AND (tag_code LIKE CONCAT('%', #{keyword}, '%')"
            + " OR tag_name LIKE CONCAT('%', #{keyword}, '%'))</if>"
            + "<if test='category != null'> AND category = #{category}</if>"
            + "<if test='status != null'> AND status = #{status}</if>"
            + "<if test='tagType != null'> AND tag_type = #{tagType}</if>"
            + "</where>";

    @Select("SELECT " + COLUMNS + " FROM std_skill_tag WHERE id = #{id}")
    SkillTagEntity findById(@Param("id") long id);

    @Select("SELECT id FROM std_skill_tag WHERE tag_code = #{tagCode}")
    Long findIdByCode(@Param("tagCode") String tagCode);

    @Select("<script>SELECT COUNT(*) FROM std_skill_tag " + FILTERS + "</script>")
    long count(@Param("keyword") String keyword, @Param("category") String category,
               @Param("status") String status, @Param("tagType") String tagType);

    @Select("<script>SELECT " + COLUMNS + " FROM std_skill_tag " + FILTERS
            + " ORDER BY id ASC LIMIT #{limit} OFFSET #{offset}</script>")
    List<SkillTagEntity> page(@Param("keyword") String keyword, @Param("category") String category,
                              @Param("status") String status, @Param("tagType") String tagType,
                              @Param("limit") int limit, @Param("offset") int offset);

    @Insert("INSERT INTO std_skill_tag (tag_code, tag_name, tag_type, category, status)"
            + " VALUES (#{tagCode}, #{tagName}, #{tagType}, #{category}, #{status})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(SkillTagEntity tag);

    @Update("UPDATE std_skill_tag SET tag_code = #{tagCode}, tag_name = #{tagName},"
            + " tag_type = #{tagType}, category = #{category}, status = #{status}"
            + " WHERE id = #{id}")
    int update(SkillTagEntity tag);

    /**
     * 指定标签的关联岗位数与热度原始因子：关联岗位数=全量有效岗位，
     * 频次=近 12 个月（currentStart 起）与上一个 12 个月（previousStart 起）的有效岗位数。
     */
    @Select("<script>"
            + "SELECT st.id AS tagId,"
            + " COUNT(DISTINCT jr.id) AS relatedJobCount,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date &gt;= #{currentStart} THEN jr.id END) AS currentFreq,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date &gt;= #{previousStart}"
            + " AND jr.publish_date &lt; #{currentStart} THEN jr.id END) AS prevFreq,"
            + " AVG(CASE WHEN jr.publish_date &gt;= #{currentStart} THEN jr.salary_std END) AS avgSalary"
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
    List<TagHeatStat> findHeatStats(@Param("tagIds") List<Long> tagIds,
                                    @Param("currentStart") LocalDate currentStart,
                                    @Param("previousStart") LocalDate previousStart);

    /** 热度归一化基线：近 12 个月标签最大频次、全岗位平均薪资与当期岗位数（用于判断同比是否可计算）。 */
    @Select("<script>SELECT"
            + " COALESCE((SELECT MAX(t.freq) FROM ("
            + "   SELECT COUNT(DISTINCT jr.id) AS freq FROM std_skill_tag st"
            + "   JOIN tag_mapping tm ON tm.std_tag_id = st.id AND tm.map_status = 'MAPPED'"
            + "   JOIN job_tag jt ON jt.id = tm.job_tag_id"
            + "   JOIN job_record jr ON jr.id = jt.job_id AND jr.duplicate_flag = 0"
            + "     AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + "     AND jr.publish_date &gt;= #{currentStart}"
            + "   GROUP BY st.id) t), 0) AS maxFreq,"
            + " (SELECT AVG(jr.salary_std) FROM job_record jr WHERE jr.duplicate_flag = 0"
            + "   AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + "   AND jr.publish_date &gt;= #{currentStart} AND jr.salary_std IS NOT NULL)"
            + " AS overallAvgSalary,"
            + " (SELECT COUNT(*) FROM job_record jr WHERE jr.duplicate_flag = 0"
            + "   AND jr.discard_flag = 0 AND jr.labeling_status = 'COMPLETED'"
            + "   AND jr.publish_date &gt;= #{currentStart}) AS currentJobCount"
            + "</script>")
    @ConstructorArgs({
            @Arg(column = "maxFreq", javaType = long.class),
            @Arg(column = "overallAvgSalary", javaType = Double.class),
            @Arg(column = "currentJobCount", javaType = long.class)
    })
    SkillHeatBaseline findBaseline(@Param("currentStart") LocalDate currentStart);

    record TagHeatStat(Long tagId, long relatedJobCount, long currentFreq, long prevFreq,
                       Double avgSalary) {
    }

    record SkillHeatBaseline(long maxFreq, Double overallAvgSalary, long currentJobCount) {
    }
}
