package com.xjy.data.mapper;

import com.xjy.data.model.SuggestionInputVO.FamilyDemandFact;
import com.xjy.data.model.SuggestionInputVO.HotSkillFact;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 建议生成分析输入查询（统计口径：去重有效职位，发布时间归属）。
 * Implements: spec.md#REQ-20、AC-25、INV-01/02/09；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@Mapper
public interface SuggestionInputMapper {

    /** 岗位侧标准技能需求：经 tag_mapping 映射到 std_skill_tag 后按岗位去重计数。 */
    @Select("SELECT st.id AS stdTagId, st.tag_name AS tagName, COUNT(DISTINCT jr.id) AS demandCount"
            + " FROM job_record jr"
            + " JOIN job_tag jt ON jt.job_id = jr.id"
            + " JOIN tag_mapping tm ON tm.job_tag_id = jt.id"
            + " AND tm.map_status = 'MAPPED' AND tm.std_tag_id IS NOT NULL"
            + " JOIN std_skill_tag st ON st.id = tm.std_tag_id"
            + " WHERE jr.discard_flag = 0 AND jr.duplicate_flag = 0"
            + " AND jr.labeling_status = 'COMPLETED' AND jr.job_family IS NOT NULL"
            + " AND jr.publish_date >= #{start} AND jr.publish_date <= #{end}"
            + " GROUP BY st.id, st.tag_name ORDER BY demandCount DESC, st.id")
    List<HotSkillFact> listHotSkills(@Param("start") LocalDate start,
                                     @Param("end") LocalDate end);

    @Select("SELECT job_family AS jobFamily, COUNT(*) AS demand FROM job_record"
            + " WHERE discard_flag = 0 AND duplicate_flag = 0"
            + " AND labeling_status = 'COMPLETED' AND job_family IS NOT NULL"
            + " AND publish_date >= #{start} AND publish_date <= #{end}"
            + " GROUP BY job_family ORDER BY demand DESC, job_family")
    List<FamilyDemandFact> listFamilyDemands(@Param("start") LocalDate start,
                                             @Param("end") LocalDate end);
}
