package com.xjy.data.mapper;

import org.apache.ibatis.annotations.Arg;
import org.apache.ibatis.annotations.ConstructorArgs;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 清洗规则持久化（内置四类：TRIM/DEDUP/OUTLIER/NORMALIZE）。
 * Implements: spec.md#REQ-76、AC-94；db-design.md#TABLE-43。
 */
@Mapper
public interface CleanRuleMapper {

    @Select("SELECT rule_code, rule_name, enabled, params, updated_by, updated_at"
            + " FROM clean_rule ORDER BY rule_code")
    @ConstructorArgs({
            @Arg(column = "rule_code", javaType = String.class),
            @Arg(column = "rule_name", javaType = String.class),
            @Arg(column = "enabled", javaType = Boolean.class),
            @Arg(column = "params", javaType = String.class),
            @Arg(column = "updated_by", javaType = String.class),
            @Arg(column = "updated_at", javaType = LocalDateTime.class)
    })
    List<RuleRow> findAll();

    @Update("UPDATE clean_rule SET enabled = #{enabled}, params = #{params},"
            + " updated_by = #{updatedBy}, updated_at = #{updatedAt}"
            + " WHERE rule_code = #{ruleCode}")
    int update(@Param("ruleCode") String ruleCode, @Param("enabled") Boolean enabled,
               @Param("params") String params, @Param("updatedBy") String updatedBy,
               @Param("updatedAt") LocalDateTime updatedAt);

    record RuleRow(String ruleCode, String ruleName, Boolean enabled, String params,
                   String updatedBy, LocalDateTime updatedAt) {
    }
}
