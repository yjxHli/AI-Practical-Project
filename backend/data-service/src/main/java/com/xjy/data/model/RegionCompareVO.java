package com.xjy.data.model;

import java.util.List;

/**
 * 区域岗位需求对比响应：TOP6 城市横向条形、【本地】标记、极差倍数与需求核心城市。
 * 极差倍数=最大值÷最小值（保留 1 位小数）；城市不足 2 个或最小值为 0 时为 null。
 * Implements: spec.md#REQ-33、AC-97；plan.md#3.2 RegionCompareVO。
 */
public record RegionCompareVO(
    List<CityDemand> cities,
    Double maxMinRatio,
    String coreCity,
    String dataScopeLabel) {

    /** 城市条形数据；local=true 表示当前账号所在城市在榜（前端高亮【本地】）。 */
    public record CityDemand(String city, long jobCount, boolean local) {
    }
}
