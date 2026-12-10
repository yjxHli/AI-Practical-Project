import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchDashboardStatCards,
  fetchDataQualityCard,
  fetchJobDetails,
  fetchEmergingWarnings,
  fetchJobTrend,
  fetchRegionComparison,
  fetchSkillRanking,
  type DashboardStatCards,
  type DataQualityCard,
  type EmergingWarning,
  type JobDemandCard,
  type JobTrend,
  type RegionComparison,
  type SkillRanking
} from '../api/dashboard'
import { ApiError } from '../types/api'
import { useAuthStore } from './auth'
import { useDashboardStore } from './dashboard'

/**
 * 前端 dashboard store 测试（分区四态加载、筛选联动、趋势视图切换、底部聚合、错误 traceId）。
 * 依据：spec.md#REQ-12、REQ-29、REQ-33、REQ-35、AC-14、AC-35、AC-97、AC-37；
 * plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

vi.mock('../api/dashboard', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/dashboard')>()
  return {
    ...actual,
    fetchDashboardStatCards: vi.fn(),
    fetchJobTrend: vi.fn(),
    fetchEmergingWarnings: vi.fn(),
    fetchSkillRanking: vi.fn(),
    fetchRegionComparison: vi.fn(),
    fetchJobDetails: vi.fn(),
    fetchDataQualityCard: vi.fn(),
    fetchLatestPeriod: vi.fn().mockResolvedValue({
      latestPublishDate: null,
      periodType: null,
      periodValue: null
    })
  }
})

const statMock = vi.mocked(fetchDashboardStatCards)
const trendMock = vi.mocked(fetchJobTrend)
const emergingWarningsMock = vi.mocked(fetchEmergingWarnings)
const rankingMock = vi.mocked(fetchSkillRanking)
const regionMock = vi.mocked(fetchRegionComparison)
const detailsMock = vi.mocked(fetchJobDetails)
const qualityMock = vi.mocked(fetchDataQualityCard)

const DEMAND: JobDemandCard = {
  totalJobs: 1200,
  yoy: { computable: true, percent: 20.0 },
  periodOverPeriod: { computable: false, percent: null },
  trend: [{ label: '07-01', count: 10 }],
  dataScopeLabel: '去重职位数'
}

const STAT_CARDS: DashboardStatCards = {
  jobDemand: DEMAND,
  skillHeat: {
    distinctTagCount: 10,
    newTagCount: 2,
    shortageCount: 3,
    monthlyTrend: [{ label: '07', count: 10 }]
  },
  aiCollab: {
    totalRatioPercent: 34.7,
    subtypes: [{ aiCollabType: 'AI_APP_DEV', label: 'AI应用开发', ratioPercent: 12.5 }],
    yoyPp: { computable: true, pp: 6.2 },
    dataScopeLabel: '去重职位数'
  },
  enterpriseCoverage: {
    companyCount: 88,
    newCompanyCount: 5,
    cityCount: 6,
    targetCompanyTotal: 100,
    matchedTargetCompanyCount: 40,
    targetCoveragePercent: 40.0,
    dataScopeLabel: '去重职位数'
  }
}

const TREND: JobTrend = { view: 'month', series: [], summaries: [], dataScopeLabel: '月度有效职位数' }
const EMERGING_WARNINGS: EmergingWarning[] = [
  { skillName: 'AI Agent 开发', growthPercent: 28.4, courseCoveragePercent: 0, warningLevel: '高预警' }
]
const RANKING: SkillRanking = { items: [], topN: 10, totalTags: 0 }
const REGION: RegionComparison = {
  cities: [{ city: '南京', jobCount: 60, local: true }],
  maxMinRatio: 1.0,
  coreCity: '南京',
  dataScopeLabel: '去重职位数'
}
const QUALITY: DataQualityCard = {
  subtitle: '数据来源仅导入',
  channels: [],
  formalRecordCount: 100,
  softwareJobCount: 90,
  qualityScorePercent: 90.0,
  recentImports: [],
  qualityReportDownloadUrl: '/api/v1/data/reports/data-quality'
}

function resolveAll(): void {
  statMock.mockResolvedValue(STAT_CARDS)
  trendMock.mockResolvedValue(TREND)
  emergingWarningsMock.mockResolvedValue(EMERGING_WARNINGS)
  rankingMock.mockResolvedValue(RANKING)
  regionMock.mockResolvedValue(REGION)
  detailsMock.mockResolvedValue({ records: [], total: 0 })
  qualityMock.mockResolvedValue(QUALITY)
}

beforeEach(() => {
  const pinia = createPinia()
  setActivePinia(pinia)
  vi.clearAllMocks()
  resolveAll()
  useAuthStore().user = { role: '数据分析员', permissions: [], dataScope: '全系统', city: '南京' }
})

describe('dashboard store', () => {
  it('AC-14/AC-35 筛选联动：指标卡与趋势按新条件请求，趋势默认月视图', async () => {
    const store = useDashboardStore()
    store.setPeriod('QUARTER', '2026Q3')
    store.applyFilter({ region: '江苏省', industry: '互联网', jobFamily: 'SOFTWARE_RD' })

    await store.load()

    const expectedFilter = {
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    }
    expect(statMock).toHaveBeenCalledWith(expectedFilter)
    expect(trendMock).toHaveBeenCalledWith(expectedFilter, 'month')
    expect(store.statCards).toEqual(STAT_CARDS)
    expect(store.trend).toEqual(TREND)
    expect(store.statError).toBeNull()
    expect(store.statEmpty).toBe(false)
  })

  it('AC-97/AC-37 底部聚合：账号城市用于本地标记，岗位明细分页抓取前 5 条', async () => {
    const store = useDashboardStore()

    await store.load()

    expect(regionMock).toHaveBeenCalledWith(expect.any(Object), '南京')
    expect(detailsMock).toHaveBeenCalledWith(expect.any(Object), 1, 5)
    expect(store.bottomCards).toEqual({
      skillRanking: RANKING,
      regionComparison: REGION,
      jobDetails: { records: [], total: 0 },
      dataQuality: QUALITY
    })
  })

  it('AC-37 岗位明细分页：切换页码仅请求当前页并更新页码', async () => {
    detailsMock.mockResolvedValue({ records: [], total: 12 })
    const store = useDashboardStore()

    await store.load()
    expect(store.jobDetailPage).toBe(1)
    expect(store.jobDetailPageCount).toBe(3)

    await store.setJobDetailPage(2)

    expect(detailsMock).toHaveBeenLastCalledWith(expect.any(Object), 2, 5)
    expect(store.jobDetailPage).toBe(2)
  })

  it('AC-14 四态加载：请求中 loading=true，成功后落数据', async () => {
    let resolve!: (value: DashboardStatCards) => void
    statMock.mockReturnValue(new Promise<DashboardStatCards>((done) => {
      resolve = done
    }))
    const store = useDashboardStore()

    const pending = store.load()
    expect(store.statLoading).toBe(true)
    expect(store.statError).toBeNull()

    resolve(STAT_CARDS)
    await pending

    expect(store.statLoading).toBe(false)
    expect(store.statCards).toEqual(STAT_CARDS)
  })

  it('AC-14 空态：指标卡接口返回空数据时 statEmpty=true', async () => {
    statMock.mockResolvedValue(null as unknown as DashboardStatCards)
    const store = useDashboardStore()

    await store.load()

    expect(store.statEmpty).toBe(true)
    expect(store.statError).toBeNull()
  })

  it('AC-14 错误态保留 traceId，供页面提示排查', async () => {
    statMock.mockRejectedValue(
      new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503, 'trace-503')
    )
    const store = useDashboardStore()

    await store.load()

    expect(store.statLoading).toBe(false)
    expect(store.statError).toEqual({
      message: '依赖服务暂不可用，请稍后重试',
      code: 'SERVICE_UNAVAILABLE',
      traceId: 'trace-503'
    })
    expect(store.statEmpty).toBe(false)
  })

  it('AC-35 趋势视图切换：仅刷新趋势且携带 view=year；重复选择不重复请求', async () => {
    const store = useDashboardStore()
    await store.load()
    expect(trendMock).toHaveBeenCalledTimes(1)

    await store.setTrendView('year')
    expect(trendMock).toHaveBeenLastCalledWith(expect.any(Object), 'year')
    expect(trendMock).toHaveBeenCalledTimes(2)

    await store.setTrendView('year')
    expect(trendMock).toHaveBeenCalledTimes(2)
  })
})
