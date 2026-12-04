package com.xjy.data.stats;

import com.xjy.data.client.CourseClient;
import com.xjy.data.mapper.SkillHeatMapper;
import com.xjy.data.model.ShortageVO;
import com.xjy.data.model.SkillSnapshotVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import com.xjy.trace.TraceContext;
import com.xjy.web.ApiException;
import com.xjy.web.ErrorCode;
import feign.FeignException;
import java.time.Duration;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 紧缺双向指标：课程技能集（curriculum-service 快照）与筛选范围岗位技能集双向差集。
 * 标识=标准技能标签 id（tag_sync STD.source_tag_ref → std_skill_tag.id，LR-03），跨库无 Join。
 * 课程快照经 Redis 短 TTL 缓存；OpenFeign 超时/不可用显式 503 失败并带 traceId（UH-17）。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/api/v1/dashboard/shortage`、#5.2 ④。
 */
@Service
public class ShortageService implements ShortagePort {

    /** 课程技能快照缓存键（关键读路径短 TTL 兜底，plan §4.1 UH-17）。 */
    static final String SNAPSHOT_CACHE_KEY = "course:skill-snapshot";
    static final Duration SNAPSHOT_TTL = Duration.ofMinutes(5);

    private static final Logger log = LoggerFactory.getLogger(ShortageService.class);

    private final CourseClient courseClient;
    private final SkillHeatMapper skillHeatMapper;
    private final StringRedisTemplate redisTemplate;

    public ShortageService(
        CourseClient courseClient,
        SkillHeatMapper skillHeatMapper,
        StringRedisTemplate redisTemplate) {
        this.courseClient = courseClient;
        this.skillHeatMapper = skillHeatMapper;
        this.redisTemplate = redisTemplate;
    }

    /** 技能热度卡"紧缺项数"=课程有、岗位无的数量（AC-18）。 */
    @Override
    public long countShortage(DashboardFilter filter) {
        return shortage(filter).courseOnlyCount();
    }

    public ShortageVO shortage(DashboardFilter filter) {
        Set<Long> courseTagIds = courseStandardTagIds();
        StatsCriteria criteria = StatsCriteria.of(
            Scope.LABELED_JOB, filter.periodStart(), filter.periodEnd(), filter);
        Set<Long> jobTagIds = new LinkedHashSet<>(skillHeatMapper.listStandardTagIds(criteria));

        long courseOnly = courseTagIds.stream().filter(id -> !jobTagIds.contains(id)).count();
        long jobOnly = jobTagIds.stream().filter(id -> !courseTagIds.contains(id)).count();
        return new ShortageVO(courseOnly, jobOnly);
    }

    /** 课程标准技能标签 id 集合（Redis 短 TTL 快照）；供紧缺指标与课程覆盖率复用。 */
    public Set<Long> courseStandardTagIds() {
        String cached = redisTemplate.opsForValue().get(SNAPSHOT_CACHE_KEY);
        if (cached != null) {
            return parseTagIds(cached);
        }

        SkillSnapshotVO snapshot;
        try {
            snapshot = courseClient.skillSnapshot();
        } catch (FeignException ex) {
            log.error("课程技能快照查询失败 traceId={}", TraceContext.currentTraceId(), ex);
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, unavailableMessage());
        }
        if (snapshot == null || snapshot.standardTagIds() == null) {
            log.error("课程技能快照契约缺失 traceId={}", TraceContext.currentTraceId());
            throw new ApiException(ErrorCode.SERVICE_UNAVAILABLE, unavailableMessage());
        }

        List<Long> tagIds = snapshot.standardTagIds();
        redisTemplate.opsForValue().set(SNAPSHOT_CACHE_KEY, joinTagIds(tagIds), SNAPSHOT_TTL);
        return new LinkedHashSet<>(tagIds);
    }

    private static Set<Long> parseTagIds(String cached) {
        if (cached.isBlank()) {
            return new LinkedHashSet<>();
        }
        return Arrays.stream(cached.split(","))
            .map(String::trim)
            .filter(value -> !value.isEmpty())
            .map(Long::valueOf)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static String joinTagIds(List<Long> tagIds) {
        return tagIds.stream().map(String::valueOf).collect(Collectors.joining(","));
    }

    private static String unavailableMessage() {
        return "课程服务不可用，紧缺指标无法计算（traceId=" + TraceContext.currentTraceId() + "）";
    }
}
