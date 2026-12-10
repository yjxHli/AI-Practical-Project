package com.xjy.data.stats;

import com.xjy.data.stats.StatsQueryPolicy.Scope;
import java.time.LocalDate;
import java.util.Map;

/**
 * 统计查询条件：统计口径范围 + 时间范围 + 筛选维度（区域/行业/岗位族）。
 * 时间归属=招聘需求发布时间；区域为长三角全域时不生成区域过滤条件。
 * regionValues/industryValues 为 SQL 匹配用的别名集合（固定下拉选项展开为库中实际值）。
 * Implements: spec.md#REQ-12、AC-14、INV-06；plan.md#2.4、#3.2、#4.3。
 */
public record StatsCriteria(
    Scope scope,
    LocalDate start,
    LocalDate end,
    String region,
    String industry,
    String jobFamily,
    String regionValues,
    String industryValues) {

    /** 区域固定选项到库中省份/城市集合的映射（用户裁决：省份→城市集合）。 */
    private static final Map<String, String> REGION_ALIASES = Map.of(
        "上海市", "上海市,上海",
        "江苏省", "江苏省,江苏,南京,苏州,无锡,常州,南通,扬州,镇江,泰州,盐城,徐州,连云港,淮安,宿迁,昆山,江阴,常熟,张家港",
        "浙江省", "浙江省,浙江,杭州,宁波,温州,嘉兴,湖州,绍兴,金华,衢州,舟山,台州,丽水,义乌",
        "安徽省", "安徽省,安徽,合肥,芜湖,蚌埠,淮南,马鞍山,淮北,铜陵,安庆,黄山,滁州,阜阳,宿州,六安,亳州,池州,宣城"
    );

    /** 行业固定选项到库中原始行业分类的别名映射（用户裁决：后端别名映射，未覆盖值待 AI 归类）。 */
    private static final Map<String, String> INDUSTRY_ALIASES = Map.of(
        "软件和信息技术", "软件,计算机,计算机软件,互联网,移动互联网,游戏,IT服务,电子商务,通信,软件和信息技术",
        "人工智能", "人工智能,AI,机器学习,深度学习,大模型",
        "工业互联网", "工业互联网,制造业,智能制造,汽车生产",
        "数字金融", "数字金融,金融,互联网金融,银行,保险,证券"
    );

    /** 兼容现有调用方：按原始区域/行业自动展开别名集合。 */
    public StatsCriteria(Scope scope, LocalDate start, LocalDate end,
                         String region, String industry, String jobFamily) {
        this(scope, start, end, region, industry, jobFamily,
            expandRegion(region), expandIndustry(industry));
    }

    public StatsCriteria {
        if (scope == null) {
            throw new IllegalArgumentException("统计口径范围不能为空");
        }
    }

    /** 由统一筛选构造统计条件；长三角全域不生成区域过滤。 */
    public static StatsCriteria of(Scope scope, LocalDate start, LocalDate end, DashboardFilter filter) {
        return new StatsCriteria(
            scope,
            start,
            end,
            filter.allYangtzeDelta() ? null : filter.region(),
            filter.industry(),
            filter.jobFamily());
    }

    private static String expandRegion(String region) {
        return region == null ? null : REGION_ALIASES.getOrDefault(region, region);
    }

    private static String expandIndustry(String industry) {
        return industry == null ? null : INDUSTRY_ALIASES.getOrDefault(industry, industry);
    }
}
