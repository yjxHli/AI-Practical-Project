package com.xjy.data.service;

import com.xjy.data.mapper.InternalTagHeatMapper;
import com.xjy.data.model.IndustryTagFreq;
import com.xjy.data.model.IndustryTagHeatVO;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 产业技能标签热度：滚动 12 个月同比增长率（统计口径统一出口）。
 * 上期频次为 0 时增长率显式 null（不可计算，不伪造）。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
@Service
public class IndustryTagHeatService {

    private final InternalTagHeatMapper internalTagHeatMapper;
    private final Clock clock;

    public IndustryTagHeatService(InternalTagHeatMapper internalTagHeatMapper, Clock clock) {
        this.internalTagHeatMapper = internalTagHeatMapper;
        this.clock = clock;
    }

    public List<IndustryTagHeatVO> heat() {
        LocalDate today = LocalDate.now(clock);
        LocalDate currentStart = today.minusMonths(12);
        LocalDate previousStart = today.minusMonths(24);
        List<IndustryTagHeatVO> result = new ArrayList<>();
        for (IndustryTagFreq row : internalTagHeatMapper.listHeat(previousStart, currentStart,
                today)) {
            result.add(new IndustryTagHeatVO(row.sourceTagRef(), row.tagName(), row.tagType(),
                    row.currentFreq(), row.previousFreq(),
                    growthRate(row.currentFreq(), row.previousFreq())));
        }
        return result;
    }

    /** 同比增长率 %，保留 1 位小数；上期为 0 显式 null。 */
    private static Double growthRate(long current, long previous) {
        if (previous <= 0) {
            return null;
        }
        return BigDecimal.valueOf((current - previous) * 100.0 / previous)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
