package com.xjy.data.service;

import com.xjy.data.mapper.FilterOptionMapper;
import com.xjy.data.model.FilterOptionsVO;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 看板与分析页筛选枚举：区域/行业读正式数据去重值，岗位族为固定四类。
 * 数据为空时返回空列表，由前端显式展示“全部”，不伪造选项。
 * Implements: spec.md#REQ-12、REQ-39；plan.md#3.2 `/api/v1/dashboard/filter-options`。
 */
@Service
public class FilterOptionService {

    private static final List<FilterOptionsVO.JobFamilyOption> JOB_FAMILIES = List.of(
            new FilterOptionsVO.JobFamilyOption("SOFTWARE_RD", "软件研发"),
            new FilterOptionsVO.JobFamilyOption("DATA_AI", "数据与 AI"),
            new FilterOptionsVO.JobFamilyOption("TEST_OPS", "测试运维"),
            new FilterOptionsVO.JobFamilyOption("PRODUCT_DESIGN", "产品设计"));

    private final FilterOptionMapper filterOptionMapper;

    public FilterOptionService(FilterOptionMapper filterOptionMapper) {
        this.filterOptionMapper = filterOptionMapper;
    }

    public FilterOptionsVO options() {
        List<String> regions = filterOptionMapper.listRegions();
        List<String> industries = filterOptionMapper.listIndustries();
        return new FilterOptionsVO(regions == null ? List.of() : regions,
                industries == null ? List.of() : industries, JOB_FAMILIES);
    }
}
