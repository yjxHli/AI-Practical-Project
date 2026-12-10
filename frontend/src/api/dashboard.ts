import { download, request } from './http'

/**
 * 看板查询 API：统一周期（季度/年度）与三维筛选（区域/行业/岗位族）。
 * Implements: spec.md#REQ-12、REQ-13、AC-14；plan.md#3.2 /api/v1/dashboard/**、#3.3 唯一 HTTP 出口。
 */

export type PeriodType = 'QUARTER' | 'YEAR' | 'RECENT_4_QUARTERS'

/** 看板筛选条件；区域/行业/岗位族为空表示不限。 */
export interface DashboardFilter {
  periodType: PeriodType
  periodValue: string
  region?: string
  industry?: string
  jobFamily?: string
}

/** 最新有数据周期：无数据时字段均为 null。 */
export interface LatestPeriod {
  latestPublishDate: string | null
  periodType: PeriodType | null
  periodValue: string | null
}

/** 同比/环比：computable=false 时 percent 必须为 null（前端展示“无法计算”）。 */
export interface ChangeRate {
  computable: boolean
  percent: number | null
}

export interface TrendPoint {
  label: string
  count: number
}

/** 岗位需求总量卡（KPI 卡）。 */
export interface JobDemandCard {
  totalJobs: number
  yoy: ChangeRate
  periodOverPeriod: ChangeRate
  trend: TrendPoint[]
  dataScopeLabel: string
}

/** 趋势点：count=存量有效职位数；available=false 时必须为 null（不伪造 0）。 */
export interface JobTrendPoint {
  label: string
  count: number | null
  newJobs: number | null
  periodOverPeriod: ChangeRate
  predicted: boolean
  available: boolean
}

export interface JobTrendSeries {
  jobFamily: string
  points: JobTrendPoint[]
}

export interface JobTrendSummary {
  jobFamily: string
  total: number
  yoy: ChangeRate
}

/** 岗位需求趋势：月视图 12 点、年视图 3 点；预测年份 predicted=true。 */
export interface JobTrend {
  view: string
  series: JobTrendSeries[]
  summaries: JobTrendSummary[]
  dataScopeLabel: string
}

/** 技能标签热度卡：去重标签数、较上期新增、紧缺项数与按月柱图。 */
export interface SkillHeatCard {
  distinctTagCount: number
  newTagCount: number
  shortageCount: number | null
  monthlyTrend: TrendPoint[]
  labelingInProgress?: boolean
}

/** AI 协同子类（固定 2 类，AI 打标输出，INV-04 不可人工修正）。 */
export interface AiCollabSubtype {
  aiCollabType: string
  label: string
  ratioPercent: number | null
}

/** AI 协同岗位结构卡：总占比、2 子类占比、同比提升 PP（分母缺失时为 null/不可计算）。 */
export interface AiCollabCard {
  totalRatioPercent: number | null
  subtypes: AiCollabSubtype[]
  yoyPp: { computable: boolean; pp: number | null }
  dataScopeLabel: string
  labelingInProgress?: boolean
}

/** 数据覆盖企业卡：去重企业、本期新增、覆盖城市、目标企业覆盖率（清单缺失为 null）。 */
export interface EnterpriseCoverageCard {
  companyCount: number
  newCompanyCount: number
  cityCount: number
  targetCompanyTotal: number
  matchedTargetCompanyCount: number
  targetCoveragePercent: number | null
  dataScopeLabel: string
}

/** 看板 4 张指标卡聚合数据。 */
export interface DashboardStatCards {
  jobDemand: JobDemandCard
  skillHeat: SkillHeatCard
  aiCollab: AiCollabCard
  enterpriseCoverage: EnterpriseCoverageCard
}

/** 技能热度排行项（Top N，得分满分 100）。 */
export interface SkillRankingItem {
  rank: number
  tagId: number
  tagName: string
  frequency: number
  growthRatePercent: number | null
  heatScore: number
  isNew: boolean
}

export interface SkillRanking {
  items: SkillRankingItem[]
  topN: number
  totalTags: number
}

/** 区域对比城市项；local=true 表示当前账号城市在榜。 */
export interface RegionCity {
  city: string
  jobCount: number
  local: boolean
}

export interface RegionComparison {
  cities: RegionCity[]
  maxMinRatio: number | null
  coreCity: string | null
  dataScopeLabel: string
}

/** 岗位需求明细项：含岗位族、紧缺指数（0-100）与状态（紧缺/关注/平稳）。 */
export interface JobDetail {
  jobName: string
  jobFamily: string
  demandCount: number
  yoy: ChangeRate
  coreSkills: string[]
  shortageIndex: number | null
  shortageStatus: string
}

/** 新兴技能预警：增速、课程覆盖率（100/0/null）与预警等级。 */
export interface EmergingWarning {
  skillName: string
  growthPercent: number | null
  courseCoveragePercent: number | null
  warningLevel: string
}

export interface PageResult<T> {
  records: T[]
  total: number
}

export interface DataQualityChannel {
  channel: string
  batchCount: number
  recordCount: number
}

export interface RecentImportTask {
  id: number
  fileName: string
  status: string
  createdAt: string
}

/** 数据覆盖与质量卡。 */
export interface DataQualityCard {
  subtitle: string
  channels: DataQualityChannel[]
  formalRecordCount: number
  softwareJobCount: number
  qualityScorePercent: number | null
  recentImports: RecentImportTask[]
  qualityReportDownloadUrl: string
}

/** 看板底部四模块聚合数据。 */
export interface BottomCardsData {
  skillRanking: SkillRanking
  regionComparison: RegionComparison
  jobDetails: PageResult<JobDetail>
  dataQuality: DataQualityCard
}

/** 空筛选维度不下发，避免后端把空字符串当作有效筛选项。 */
export function dashboardParams(filter: DashboardFilter): Record<string, string> {
  const params: Record<string, string> = {
    periodType: filter.periodType,
    periodValue: filter.periodValue
  }
  if (filter.region) {
    params.region = filter.region
  }
  if (filter.industry) {
    params.industry = filter.industry
  }
  if (filter.jobFamily) {
    params.jobFamily = filter.jobFamily
  }
  return params
}

/** "无法计算"统一文案映射：不可计算或百分比缺失时不显示 0%。 */
export function changeRateText(rate: ChangeRate | null | undefined): string {
  if (!rate || !rate.computable || rate.percent === null || rate.percent === undefined) {
    return '无法计算'
  }
  return `${rate.percent.toFixed(1)}%`
}

/** 岗位需求总量卡：GET /dashboard/job-demand。 */
export function fetchJobDemand(filter: DashboardFilter): Promise<JobDemandCard> {
  return request<JobDemandCard>({
    url: '/dashboard/job-demand',
    method: 'get',
    params: dashboardParams(filter)
  })
}

/** 技能标签热度卡：GET /dashboard/skill-heat。 */
export function fetchSkillHeatCard(filter: DashboardFilter): Promise<SkillHeatCard> {
  return request<SkillHeatCard>({
    url: '/dashboard/skill-heat',
    method: 'get',
    params: dashboardParams(filter)
  })
}

/** AI 协同岗位结构卡：GET /dashboard/ai-collab。 */
export function fetchAiCollabCard(filter: DashboardFilter): Promise<AiCollabCard> {
  return request<AiCollabCard>({
    url: '/dashboard/ai-collab',
    method: 'get',
    params: dashboardParams(filter)
  })
}

/** 数据覆盖企业卡：GET /dashboard/enterprise-coverage。 */
export function fetchEnterpriseCoverageCard(
  filter: DashboardFilter
): Promise<EnterpriseCoverageCard> {
  return request<EnterpriseCoverageCard>({
    url: '/dashboard/enterprise-coverage',
    method: 'get',
    params: dashboardParams(filter)
  })
}

/** 看板 4 张指标卡：并行拉取并聚合为组件契约（REQ-13/14/30/31）。 */export async function fetchDashboardStatCards(
  filter: DashboardFilter
): Promise<DashboardStatCards> {
  const [jobDemand, skillHeat, aiCollab, enterpriseCoverage] = await Promise.all([
    fetchJobDemand(filter),
    fetchSkillHeatCard(filter),
    fetchAiCollabCard(filter),
    fetchEnterpriseCoverageCard(filter)
  ])
  return { jobDemand, skillHeat, aiCollab, enterpriseCoverage }
}

/** 筛选枚举：区域（工作城市）、行业与岗位族由后端字典提供。 */
export interface FilterOptions {
  regions: string[]
  industries: string[]
  jobFamilies: Array<{ value: string; label: string }>
}

/** 看板与分析页共用筛选枚举：GET /dashboard/filter-options。 */
export function fetchFilterOptions(): Promise<FilterOptions> {
  return request<FilterOptions>({
    url: '/dashboard/filter-options',
    method: 'get'
  })
}

/** 最新有数据周期：前端首次进入时用于默认周期回退（无数据返回 null）。 */
export function fetchLatestPeriod(): Promise<LatestPeriod> {
  return request<LatestPeriod>({
    url: '/dashboard/latest-period',
    method: 'get'
  })
}

/** 岗位需求趋势视图粒度：月视图近 12 月 / 年视图近 3 年。 */
export type TrendView = 'month' | 'year'

/** 岗位需求趋势：GET /dashboard/job-trend（REQ-29）。 */
export function fetchJobTrend(
  filter: DashboardFilter,
  view: TrendView = 'month'
): Promise<JobTrend> {
  return request<JobTrend>({
    url: '/dashboard/job-trend',
    method: 'get',
    params: { ...dashboardParams(filter), view }
  })
}

/** 新兴技能预警：GET /dashboard/emerging-warnings。 */
export function fetchEmergingWarnings(filter: DashboardFilter): Promise<EmergingWarning[]> {
  return request<EmergingWarning[]>({
    url: '/dashboard/emerging-warnings',
    method: 'get',
    params: dashboardParams(filter)
  })
}

/** 技能热度排行：GET /dashboard/skill-ranking（REQ-32）。 */
export function fetchSkillRanking(filter: DashboardFilter, topN?: number): Promise<SkillRanking> {
  return request<SkillRanking>({
    url: '/dashboard/skill-ranking',
    method: 'get',
    params: topN === undefined
      ? dashboardParams(filter)
      : { ...dashboardParams(filter), topN }
  })
}

/** 区域岗位需求对比：GET /dashboard/region-comparison（REQ-33）。 */
export function fetchRegionComparison(
  filter: DashboardFilter,
  city?: string
): Promise<RegionComparison> {
  const params: Record<string, string> = dashboardParams(filter)
  if (city) {
    params.city = city
  }
  return request<RegionComparison>({
    url: '/dashboard/region-comparison',
    method: 'get',
    params
  })
}

/** 岗位需求明细（分页）：GET /dashboard/job-details（REQ-35）。 */
export function fetchJobDetails(
  filter: DashboardFilter,
  page: number = 1,
  size: number = 5
): Promise<PageResult<JobDetail>> {
  return request<PageResult<JobDetail>>({
    url: '/dashboard/job-details',
    method: 'get',
    params: { ...dashboardParams(filter), page, size }
  })
}

/** 数据覆盖与质量卡：GET /dashboard/data-quality（REQ-36，全局正式表口径）。 */
export function fetchDataQualityCard(): Promise<DataQualityCard> {
  return request<DataQualityCard>({
    url: '/dashboard/data-quality',
    method: 'get'
  })
}

/** 下载数据质量报告（CSV，需 JWT；走带鉴权的 blob 下载）。 */
export function downloadDataQualityReport(): Promise<Blob> {
  return download({ url: '/data/reports/data-quality', method: 'get' })
}
