package com.xjy.data.mapper;

import com.xjy.data.model.DailyJobCount;
import com.xjy.data.stats.StatsCriteria;
import java.time.LocalDate;
import java.util.List;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 看板/分析统计查询：全部经 StatsQueryPolicy 过滤口径（AD-09），筛选维度随条件进入 SQL。
 * Implements: spec.md#INV-01、INV-02、INV-09、REQ-12、AC-14；plan.md#2.4、#4.3。
 */
@Mapper
public interface StatsMapper {

    /**
     * 按统计口径、时间范围（含边界，可为空）与筛选维度计数。
     */
    long countJobs(@Param("criteria") StatsCriteria criteria);

    /** 筛选范围内标注未完成（labeling_status<>'COMPLETED'）的去重岗位数（INV-09 展示用）。 */
    long countUnlabeledJobs(@Param("criteria") StatsCriteria criteria);

    /**
     * 按招聘需求发布日期分组的岗位计数（时间范围必填），用于看板微趋势。
     */
    List<DailyJobCount> countByPublishDate(@Param("criteria") StatsCriteria criteria);

    /** 最新有有效岗位的发布日期（默认周期自动回退用；无有效岗位返回 null）。 */
    LocalDate latestPublishDate();

    /** 平均招聘周期（天）：发布日期至导入/采集时间的平均间隔，缺失或倒挂记录不计入。 */
    Double averageRecruitDays(@Param("criteria") StatsCriteria criteria);

    /** 技能标签命中给定标准标签集合的去重岗位数（课程覆盖率分子）。 */
    long countJobsWithStdTags(@Param("criteria") StatsCriteria criteria,
                              @Param("tagIds") List<Long> tagIds);
}
