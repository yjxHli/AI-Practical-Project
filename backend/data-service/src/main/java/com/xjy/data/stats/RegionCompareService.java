package com.xjy.data.stats;

import com.xjy.data.mapper.RegionCompareMapper;
import com.xjy.data.model.CityJobCount;
import com.xjy.data.model.RegionCompareVO;
import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Service;

/**
 * 区域岗位需求对比服务：岗位数 TOP6 城市动态取前，当前账号城市在榜时标记【本地】。
 * 极差倍数=最大值÷最小值，需求核心=岗位数最多城市（动态生成）。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 `/api/v1/dashboard/region-comparison`。
 */
@Service
public class RegionCompareService {

    static final int TOP_CITIES = 6;
    private static final String DATA_SCOPE_LABEL = "去重有效职位数";

    private final RegionCompareMapper regionCompareMapper;

    public RegionCompareService(RegionCompareMapper regionCompareMapper) {
        this.regionCompareMapper = regionCompareMapper;
    }

    public RegionCompareVO compare(DashboardFilter filter, String localCity) {
        StatsCriteria criteria = StatsCriteria.of(
            Scope.EFFECTIVE_JOB, filter.periodStart(), filter.periodEnd(), filter);
        List<CityJobCount> rows = regionCompareMapper.listCityJobCounts(criteria);
        List<CityJobCount> topCities = rows == null ? List.of() : rows.stream()
            .filter(row -> row.getCity() != null && !row.getCity().isBlank())
            .sorted(Comparator.comparingLong(CityJobCount::getCount).reversed()
                .thenComparing(CityJobCount::getCity))
            .limit(TOP_CITIES)
            .toList();

        String normalizedLocalCity = localCity == null ? null : localCity.trim();
        List<RegionCompareVO.CityDemand> cities = new ArrayList<>(topCities.size());
        for (CityJobCount row : topCities) {
            boolean local = normalizedLocalCity != null
                && !normalizedLocalCity.isEmpty()
                && normalizedLocalCity.equals(row.getCity());
            cities.add(new RegionCompareVO.CityDemand(row.getCity(), row.getCount(), local));
        }

        String coreCity = topCities.isEmpty() ? null : topCities.get(0).getCity();
        return new RegionCompareVO(cities, maxMinRatio(topCities), coreCity, DATA_SCOPE_LABEL);
    }

    /** 极差倍数=最大值÷最小值（1 位小数）；上榜城市不足 2 个或最小值为 0 时不可计算。 */
    private static Double maxMinRatio(List<CityJobCount> topCities) {
        if (topCities.size() < 2) {
            return null;
        }
        long max = topCities.get(0).getCount();
        long min = topCities.get(topCities.size() - 1).getCount();
        if (min <= 0) {
            return null;
        }
        return BigDecimal.valueOf((double) max / min)
            .setScale(1, RoundingMode.HALF_UP).doubleValue();
    }
}
