package com.xjy.data.service;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.StatsMapper;
import com.xjy.data.mapper.SuggestionInputMapper;
import com.xjy.data.model.SkillSnapshotVO;
import com.xjy.data.model.SuggestionInputVO;
import com.xjy.data.stats.DashboardFilter;
import com.xjy.data.stats.StatsCriteria;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

/**
 * 建议生成分析输入装配：岗位侧技能需求 + 岗位族需求 + 课程技能快照 + 样本量。
 * 课程快照经 OpenFeign 获取，不可用显式 503（UH-17），不返回空集合蒙混。
 * Implements: spec.md#REQ-20、AC-25；plan.md#3.2 `/internal/data/suggestion-input`。
 */
@Service
public class SuggestionInputService {

    private final StatsMapper statsMapper;
    private final SuggestionInputMapper suggestionInputMapper;
    private final CourseClient courseClient;

    public SuggestionInputService(StatsMapper statsMapper,
                                  SuggestionInputMapper suggestionInputMapper,
                                  CourseClient courseClient) {
        this.statsMapper = statsMapper;
        this.suggestionInputMapper = suggestionInputMapper;
        this.courseClient = courseClient;
    }

    public SuggestionInputVO input(String periodType, String periodValue) {
        DashboardFilter filter = new DashboardFilter(
                DashboardFilter.parsePeriodType(periodType), periodValue, null, null, null);
        long sampleSize = statsMapper.countJobs(new StatsCriteria(Scope.EFFECTIVE_JOB,
                filter.periodStart(), filter.periodEnd(), null, null, null));
        SkillSnapshotVO snapshot;
        try {
            snapshot = courseClient.skillSnapshot();
        } catch (RuntimeException ex) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "课程技能快照不可用，无法生成建议输入");
        }
        if (snapshot == null || snapshot.standardTagIds() == null) {
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE,
                    "课程技能快照不可用，无法生成建议输入");
        }
        return new SuggestionInputVO(sampleSize,
                suggestionInputMapper.listHotSkills(filter.periodStart(), filter.periodEnd()),
                snapshot.standardTagIds(),
                suggestionInputMapper.listFamilyDemands(filter.periodStart(), filter.periodEnd()));
    }
}
