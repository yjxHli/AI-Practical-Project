package com.xjy.data.service;

import com.xjy.data.mapper.BrandStatsMapper;
import com.xjy.data.model.BrandStatsVO;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录页品牌统计口径测试（T041）。
 * Implements: spec.md#REQ-28、AC-33、INV-01/INV-06；plan.md#3.2 /api/v1/brand/stats。
 */
class BrandStatsServiceTest {

    private final BrandStatsMapper brandStatsMapper = mock(BrandStatsMapper.class);
    private final BrandStatsService brandStatsService = new BrandStatsService(brandStatsMapper);

    @Test
    @DisplayName("AC-33 去重口径：岗位需求=招聘记录=去重后记录数，企业/城市/标签均去重统计")
    void ac33_stats_usesDeduplicatedCaliber() {
        when(brandStatsMapper.countValidJobs()).thenReturn(100L);
        when(brandStatsMapper.countDistinctSkillTags()).thenReturn(40L);
        when(brandStatsMapper.countValidCompanies()).thenReturn(12L);
        when(brandStatsMapper.countValidCities()).thenReturn(5L);

        BrandStatsVO stats = brandStatsService.stats();

        assertThat(stats.jobDemand()).isEqualTo(100);
        assertThat(stats.records()).isEqualTo(100);
        assertThat(stats.skillTags()).isEqualTo(40);
        assertThat(stats.enterprises()).isEqualTo(12);
        assertThat(stats.cities()).isEqualTo(5);
        verify(brandStatsMapper).countValidCompanies();
        verify(brandStatsMapper).countValidCities();
        verify(brandStatsMapper).countDistinctSkillTags();
    }

    @Test
    @DisplayName("AC-33 导入/判重后实时联动：每次查询实时读取最新统计，不缓存")
    void ac33_stats_reflectsDataChangesImmediately() {
        when(brandStatsMapper.countValidJobs()).thenReturn(100L, 90L);
        when(brandStatsMapper.countDistinctSkillTags()).thenReturn(40L, 39L);
        when(brandStatsMapper.countValidCompanies()).thenReturn(12L, 11L);
        when(brandStatsMapper.countValidCities()).thenReturn(5L);

        assertThat(brandStatsService.stats().jobDemand()).isEqualTo(100);

        BrandStatsVO afterDuplicateMark = brandStatsService.stats();
        assertThat(afterDuplicateMark.jobDemand()).isEqualTo(90);
        assertThat(afterDuplicateMark.records()).isEqualTo(90);
        assertThat(afterDuplicateMark.skillTags()).isEqualTo(39);
        assertThat(afterDuplicateMark.enterprises()).isEqualTo(11);
        verify(brandStatsMapper, times(2)).countValidJobs();
    }
}
