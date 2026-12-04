package com.xjy.data.mapper;

import com.xjy.data.model.IndustryTagVO;
import com.xjy.data.model.StdTagVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 课程侧标签同步源查询（只读）。
 * 产业技能标签=岗位侧去重标签（job_tag 原文派生，排除重复标记）；标准技能标签取自 std_skill_tag。
 * Implements: spec.md#REQ-53、REQ-07；plan.md#3.2 `/internal/data/tags`；db-design.md#TABLE-19/20/35。
 */
@Mapper
public interface InternalTagMapper {

    @Select("SELECT jt.tag_name AS sourceTagRef, jt.tag_name AS tagName, MIN(jt.tag_type) AS tagType"
            + " FROM job_tag jt JOIN job_record jr ON jt.job_id = jr.id"
            + " WHERE jr.duplicate_flag = 0 GROUP BY jt.tag_name ORDER BY jt.tag_name")
    List<IndustryTagVO> listIndustryTags();

    @Select("SELECT id, tag_code AS tagCode, tag_name AS tagName, tag_type AS tagType"
            + " FROM std_skill_tag ORDER BY id")
    List<StdTagVO> listStdTags();
}
