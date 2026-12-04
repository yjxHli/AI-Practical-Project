package com.xjy.data.mapper;

import com.xjy.data.model.TargetCompanyVO;
import java.time.LocalDateTime;
import java.util.List;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

/**
 * 【软数智云】目标企业清单（TABLE-45 target_company）：摘要、覆盖率分子、全量替换写入。
 * 覆盖率分母=清单去重企业数；分子=清单企业名称在 company 中已有导入数据的企业数。
 * Implements: spec.md#REQ-31、AC-72；plan.md#3.2、db-design.md#TABLE-45。
 */
@Mapper
public interface TargetCompanyMapper {

    @Select("SELECT COUNT(*) FROM target_company")
    long countAll();

    @Select("SELECT MAX(imported_at) FROM target_company")
    LocalDateTime findLastImportedAt();

    List<TargetCompanyVO> selectPage(@Param("offset") int offset, @Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM target_company tc WHERE EXISTS ("
        + "SELECT 1 FROM company c WHERE c.company_name = tc.company_name)")
    long countMatchedCompanies();

    @Delete("DELETE FROM target_company")
    int deleteAll();

    int insertBatch(@Param("names") List<String> names,
                    @Param("sourceFile") String sourceFile,
                    @Param("importedAt") LocalDateTime importedAt,
                    @Param("importedBy") String importedBy);
}
