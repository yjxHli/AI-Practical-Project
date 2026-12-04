package com.xjy.data.service;

import com.xjy.data.mapper.BrandStatsMapper;
import com.xjy.data.model.BrandStatsVO;
import org.springframework.stereotype.Service;

/**
 * 登录页品牌统计：每次请求实时读取去重口径统计（不缓存，导入/判重后立即联动）。
 * Implements: spec.md#REQ-28、AC-33、INV-06；plan.md#3.2 /api/v1/brand/stats。
 */
@Service
public class BrandStatsService {

    private final BrandStatsMapper brandStatsMapper;

    public BrandStatsService(BrandStatsMapper brandStatsMapper) {
        this.brandStatsMapper = brandStatsMapper;
    }

    public BrandStatsVO stats() {
        long validJobs = brandStatsMapper.countValidJobs();
        return new BrandStatsVO(validJobs,
                brandStatsMapper.countDistinctSkillTags(),
                brandStatsMapper.countValidCompanies(),
                brandStatsMapper.countValidCities(),
                validJobs);
    }
}
