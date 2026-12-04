package com.xjy.data.service;

import com.xjy.data.mapper.InternalTagHeatMapper;
import com.xjy.data.model.IndustryTagFreq;
import com.xjy.data.model.IndustryTagHeatVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * T198：产业技能标签热度增长率测试（REQ-54）。
 * 滚动 12 个月同比，保留 1 位小数；上期频次 0 时显式 null。
 * Implements: spec.md#REQ-54、AC-54；plan.md#3.2 `/internal/data/industry-tag-heat`。
 */
@DisplayName("IndustryTagHeatService 技能增长率（REQ-54）")
class IndustryTagHeatServiceTest {

    private final InternalTagHeatMapper mapper = mock(InternalTagHeatMapper.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-11-30T02:00:00Z"),
            ZoneId.of("Asia/Shanghai"));
    private IndustryTagHeatService service;

    @BeforeEach
    void setUp() {
        service = new IndustryTagHeatService(mapper, clock);
    }

    @Test
    @DisplayName("REQ-54 滚动 12 个月同比：正增长/零增长/负增长/上期为 0 显式 null")
    void req54_growthRateUsesRollingTwelveMonths() {
        LocalDate today = LocalDate.now(clock);
        when(mapper.listHeat(today.minusMonths(24), today.minusMonths(12), today)).thenReturn(List.of(
                new IndustryTagFreq("Java", "Java", "技能", 10L, 5L),
                new IndustryTagFreq("Spring", "Spring", "工具", 4L, 4L),
                new IndustryTagFreq("SQL", "SQL", "技能", 2L, 4L),
                new IndustryTagFreq("Rust", "Rust", "技能", 5L, 0L)));

        List<IndustryTagHeatVO> result = service.heat();

        assertThat(result).hasSize(4);
        assertThat(result.get(0).growthRate()).isEqualTo(100.0);
        assertThat(result.get(1).growthRate()).isEqualTo(0.0);
        assertThat(result.get(2).growthRate()).isEqualTo(-50.0);
        assertThat(result.get(3).growthRate()).isNull();
        verify(mapper).listHeat(eq(today.minusMonths(24)), eq(today.minusMonths(12)), eq(today));
    }

    @Test
    @DisplayName("REQ-54 增长率保留 1 位小数（四舍五入）")
    void req54_growthRateRoundedToOneDecimal() {
        LocalDate today = LocalDate.now(clock);
        when(mapper.listHeat(today.minusMonths(24), today.minusMonths(12), today)).thenReturn(List.of(
                new IndustryTagFreq("K8s", "K8s", "工具", 7L, 3L)));

        List<IndustryTagHeatVO> result = service.heat();

        assertThat(result.get(0).growthRate()).isEqualTo(133.3);
    }
}
