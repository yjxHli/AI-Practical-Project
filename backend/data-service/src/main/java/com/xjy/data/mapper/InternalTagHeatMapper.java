package com.xjy.data.mapper;

import com.xjy.data.model.IndustryTagFreq;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 产业技能标签热度聚合（岗位侧标签，去重口径 INV-01）。
 * 本期=[currentStart, today)，上期=[previousStart, currentStart)；两窗口按发布日期归属。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
@Mapper
public interface InternalTagHeatMapper {

    @Select("SELECT jt.tag_name AS sourceTagRef, jt.tag_name AS tagName, MIN(jt.tag_type) AS tagType,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date >= #{currentStart} THEN jr.id END)"
            + " AS currentFreq,"
            + " COUNT(DISTINCT CASE WHEN jr.publish_date < #{currentStart} THEN jr.id END)"
            + " AS previousFreq"
            + " FROM job_tag jt JOIN job_record jr ON jt.job_id = jr.id"
            + " WHERE jr.duplicate_flag = 0 AND jr.publish_date >= #{previousStart}"
            + " AND jr.publish_date < #{today}"
            + " GROUP BY jt.tag_name ORDER BY jt.tag_name")
    List<IndustryTagFreq> listHeat(@Param("previousStart") LocalDate previousStart,
                                   @Param("currentStart") LocalDate currentStart,
                                   @Param("today") LocalDate today);
}
