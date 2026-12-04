package com.xjy.data.mapper;

import com.xjy.data.model.CompanyRef;
import com.xjy.data.model.JobRecordEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 校验入库写入（SQL 见 mapper/ImportValidateMapper.xml）。
 * Implements: spec.md#REQ-05、AC-56、INV-01/INV-08；plan.md#3.2 导入链路。
 */
@Mapper
public interface ImportValidateMapper {

    CompanyRef findCompany(@Param("companyName") String companyName);

    int insertCompany(CompanyRef company);

    int updateCompanyProfile(CompanyRef company);

    int insertJobRecord(JobRecordEntity record);
}
