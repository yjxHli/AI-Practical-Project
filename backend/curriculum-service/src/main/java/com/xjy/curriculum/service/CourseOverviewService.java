package com.xjy.curriculum.service;

import com.xjy.curriculum.mapper.CourseOverviewMapper;
import com.xjy.curriculum.mapper.CourseSystemMapper;
import com.xjy.curriculum.model.CatalogCount;
import com.xjy.curriculum.model.CourseCatalog;
import com.xjy.curriculum.model.CourseOverviewVO;
import com.xjy.curriculum.model.CourseSystemVO;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 课程体系概览：体系信息、课程/技能点指标、待更新提示、知识图谱覆盖率。
 * 覆盖方向/最近更新/本版新增因数据模型缺字段显式返回 null（方案 A，不伪造）。
 * Implements: spec.md#REQ-52、AC-52；plan.md#3.2 `/course-systems/{id}/overview`。
 */
@Service
public class CourseOverviewService {

    private final CourseSystemMapper courseSystemMapper;
    private final CourseOverviewMapper overviewMapper;

    public CourseOverviewService(CourseSystemMapper courseSystemMapper,
                                 CourseOverviewMapper overviewMapper) {
        this.courseSystemMapper = courseSystemMapper;
        this.overviewMapper = overviewMapper;
    }

    public CourseOverviewVO overview(long systemId) {
        CourseSystemVO system = courseSystemMapper.findById(systemId);
        if (system == null) {
            throw new ApiException(ErrorCode.NOT_FOUND, "课程体系不存在: " + systemId);
        }
        long courseTotal = overviewMapper.countCourses(systemId);
        long skillPointTotal = overviewMapper.countSkillPoints(systemId);
        long covered = overviewMapper.countCoveredIndustryTags(systemId);
        long industryTotal = overviewMapper.countIndustryTags();
        return new CourseOverviewVO(system.id(), system.majorName(), system.academicYear(),
                system.versionNo(), system.remark(),
                null, null,
                courseTotal, catalogCounts(systemId),
                skillPointTotal, overviewMapper.countNewSkillPointsInVersion(systemId),
                overviewMapper.countPendingUpdateHints(),
                overviewMapper.countHighPriorityHints(),
                coveragePercent(covered, industryTotal), covered, industryTotal);
    }

    /** 三个课程目录固定返回，未建课程计 0，便于概览卡片直接展示。 */
    private List<CourseOverviewVO.CatalogCountVO> catalogCounts(long systemId) {
        Map<String, Long> counts = new HashMap<>();
        for (CatalogCount row : overviewMapper.countCoursesByCatalog(systemId)) {
            counts.put(row.getCatalog(), row.getCount());
        }
        List<CourseOverviewVO.CatalogCountVO> views = new ArrayList<>();
        for (CourseCatalog catalog : CourseCatalog.values()) {
            views.add(new CourseOverviewVO.CatalogCountVO(catalog.name(), catalog.getLabel(),
                    counts.getOrDefault(catalog.name(), 0L)));
        }
        return views;
    }

    /** OPEN-07 覆盖率：被课程技能点关联的产业标签 ÷ 产业标签总数；分母为 0 显式不可计算。 */
    private static Double coveragePercent(long covered, long total) {
        if (total <= 0) {
            return null;
        }
        return BigDecimal.valueOf(covered * 100.0 / total)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
