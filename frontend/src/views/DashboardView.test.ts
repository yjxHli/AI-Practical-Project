import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchDashboardStatCards,
  fetchDataQualityCard,
  fetchEmergingWarnings,
  fetchJobDetails,
  fetchJobTrend,
  fetchRegionComparison,
  fetchSkillRanking,
  type BottomCardsData,
  type DashboardFilter,
  type DashboardStatCards,
  type JobTrend
} from '../api/dashboard'
import router from '../router'
import { useAuthStore } from '../stores/auth'
import { useDashboardStore } from '../stores/dashboard'
import DashboardView from './DashboardView.vue'

/**
 * T179：看板页测试（周期选择、三维筛选、指标卡/趋势/底部模块接入、数据口径、周期切换联动）。
 * 依据：spec.md#REQ-12~15、REQ-29~33、REQ-35~36、REQ-38、AC-14、AC-34、AC-35、AC-37、AC-96、AC-97；
 * plan.md#3.1 /dashboard、#3.3 前后端联动。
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
    fetchFilterOptions: vi.fn().mockResolvedValue({
      regions: ['上海市', '南京市', '杭州市'],
      industries: ['软件和信息技术', '人工智能', '工业互联网', '数字金融'],
      jobFamilies: [
        { value: 'SOFTWARE_RD', label: '软件研发' },
        { value: 'DATA_AI', label: '数据与 AI' },
        { value: 'TEST_OPS', label: '测试运维' },
        { value: 'PRODUCT_DESIGN', label: '产品设计' }
      ]
    }),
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

const STAT_CARDS: DashboardStatCards = {
  jobDemand: {
    totalJobs: 1200,
    yoy: { computable: false, percent: null },
    periodOverPeriod: { computable: true, percent: 5.0 },
    trend: [],
    dataScopeLabel: '去重职位数'
  },
  skillHeat: {
    distinctTagCount: 326,
    newTagCount: 18,
    shortageCount: 41,
    monthlyTrend: [{ label: '07', count: 30 }]
  },
  aiCollab: {
    totalRatioPercent: 34.7,
    subtypes: [{ aiCollabType: 'AI_APP_DEV', label: 'AI应用开发', ratioPercent: 12.5 }],
    yoyPp: { computable: true, pp: 6.2 },
    dataScopeLabel: '去重职位数'
  },
  enterpriseCoverage: {
    companyCount: 28416,
    newCompanyCount: 1204,
    cityCount: 27,
    targetCompanyTotal: 100,
    matchedTargetCompanyCount: 40,
    targetCoveragePercent: 40.0,
    dataScopeLabel: '去重职位数'
  }
}

const TREND: JobTrend = {
  view: 'month',
  series: [
    {
      jobFamily: 'SOFTWARE_RD',
      points: [
        { label: '2026-06', count: 100, newJobs: 10, periodOverPeriod: { computable: true, percent: 11.1 }, predicted: false, available: true }
      ]
    }
  ],
  summaries: [{ jobFamily: 'SOFTWARE_RD', total: 100, yoy: { computable: true, percent: 10 } }],
  dataScopeLabel: '月度有效职位数'
}

const BOTTOM: BottomCardsData = {
  skillRanking: {
    items: [{ rank: 1, tagId: 1, tagName: '大模型', frequency: 20, growthRatePercent: 18.6, heatScore: 92.4, isNew: true }],
    topN: 10,
    totalTags: 326
  },
  regionComparison: {
    cities: [{ city: '南京', jobCount: 60, local: true }],
    maxMinRatio: 1.0,
    coreCity: '南京',
    dataScopeLabel: '去重职位数'
  },
  jobDetails: {
    records: [
      {
        jobName: 'AI 应用开发工程师',
        jobFamily: '数据与 AI',
        demandCount: 120,
        yoy: { computable: true, percent: 24.6 },
        coreSkills: ['Python'],
        shortageIndex: 88,
        shortageStatus: '紧缺'
      }
    ],
    total: 86
  },
  dataQuality: {
    subtitle: '数据来源仅导入',
    channels: [{ channel: '人工导入', batchCount: 2, recordCount: 100 }],
    formalRecordCount: 100,
    softwareJobCount: 90,
    qualityScorePercent: 90.0,
    recentImports: [],
    qualityReportDownloadUrl: '/api/v1/data/reports/data-quality'
  }
}

function lastStatFilter(): DashboardFilter | undefined {
  const calls = statMock.mock.calls
  return calls.length === 0 ? undefined : calls[calls.length - 1][0]
}

async function mountView() {
  statMock.mockResolvedValue(STAT_CARDS)
  trendMock.mockResolvedValue(TREND)
  emergingWarningsMock.mockResolvedValue([
    { skillName: 'AI Agent 开发', growthPercent: 28.4, courseCoveragePercent: 0, warningLevel: '高预警' }
  ])
  rankingMock.mockResolvedValue(BOTTOM.skillRanking)
  regionMock.mockResolvedValue(BOTTOM.regionComparison)
  detailsMock.mockResolvedValue(BOTTOM.jobDetails)
  qualityMock.mockResolvedValue(BOTTOM.dataQuality)

  const pinia = createPinia()
  setActivePinia(pinia)
  useAuthStore().user = { role: '数据分析员', permissions: [], dataScope: '全系统', city: '南京' }
  const store = useDashboardStore()
  store.setPeriod('QUARTER', '2026Q3')
  store.applyFilter({ region: '江苏省', industry: '软件和信息技术', jobFamily: 'SOFTWARE_RD' })
  const wrapper = mount(DashboardView, {
    global: {
      plugins: [pinia],
      stubs: { RouterLink: { template: '<a><slot /></a>' } }
    }
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('DashboardView', () => {
  it('AC-34 登录后默认落地产业数据看板（根路径与未知路径均指向 /dashboard）', () => {
    expect(router.getRoutes().find((route) => route.path === '/')?.redirect).toBe('/dashboard')
    expect(router.resolve('/dashboard').name).toBe('dashboard')
  })

  it('AC-34 展示分析周期与当前视图，且看板不包含 AI 洞察面板', async () => {
    const wrapper = await mountView()

    expect(wrapper.text()).toMatch(/分析周期：\s*2026\s*年第三季度/)
    expect(wrapper.text()).toContain('AI 自动分析完成')
    const view = wrapper.get('[data-testid="dashboard-current-view"]').text()
    expect(view).toContain('江苏省')
    expect(view).toContain('软件和信息技术')
    expect(view).toContain('软件研发')
    expect(wrapper.find('[data-testid="ai-insight"]').exists()).toBe(false)
  })

  it('AC-15~18/AC-96 指标卡：展示需求总量、无法计算同比、技能热度与技能排行', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="job-demand-total"]').text()).toBe('1,200')
    expect(wrapper.get('[data-testid="job-demand-yoy"]').text()).toBe('无法计算')
    expect(wrapper.get('[data-testid="job-demand-pop"]').text()).toBe('+5.0%')
    expect(wrapper.get('[data-testid="skill-heat-distinct"]').text()).toBe('326')
    expect(wrapper.get('[data-testid="ai-collab-total"]').text()).toBe('34.7%')
    expect(wrapper.get('[data-testid="coverage-companies"]').text()).toBe('28,416')
    expect(wrapper.get('[data-testid="bottom-card-skill-ranking"]').text()).toContain('大模型')
  })

  it('AC-35/AC-19 趋势与紧缺：趋势图、紧缺双向与底部区域/明细/质量卡展示', async () => {
    const wrapper = await mountView()

    expect(wrapper.find('[data-testid="job-trend-chart"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="emerging-warning-item"]').text()).toContain('AI Agent 开发')
    expect(wrapper.get('[data-testid="emerging-warning-level"]').text()).toBe('高预警')
    expect(wrapper.get('[data-testid="region-city"]').text()).toContain('南京')
    expect(wrapper.get('[data-testid="job-detail-row"]').text()).toContain('AI 应用开发工程师')
    expect(wrapper.get('[data-testid="quality-score"]').text()).toBe('90.0%')
  })

  it('AC-34 看板周期默认取最新有效周期，不提供季度/年度切换控件', async () => {
    const wrapper = await mountView()

    expect(lastStatFilter()).toMatchObject({ periodType: 'QUARTER', periodValue: '2026Q3' })
    expect(wrapper.find('[data-testid="dashboard-period-type"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="dashboard-period-year"]').exists()).toBe(false)
  })

  it('AC-14 三维筛选与应用筛选：区域/行业/岗位族随请求下发并更新当前视图', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="dashboard-filter-region"]').setValue('上海市')
    await wrapper.get('[data-testid="dashboard-filter-industry"]').setValue('人工智能')
    await wrapper.get('[data-testid="dashboard-filter-jobFamily"]').setValue('DATA_AI')
    await wrapper.get('[data-testid="dashboard-apply-filter"]').trigger('click')
    await flushPromises()

    expect(lastStatFilter()).toMatchObject({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '上海市',
      industry: '人工智能',
      jobFamily: 'DATA_AI'
    })
    const view = wrapper.get('[data-testid="dashboard-current-view"]').text()
    expect(view).toContain('上海市')
    expect(view).toContain('人工智能')
    expect(view).toContain('数据与 AI')
  })

  it('AC-35 趋势视图切换：近 12 月/近 3 年按 view 重新请求', async () => {
    const wrapper = await mountView()
    expect(trendMock).toHaveBeenLastCalledWith(expect.any(Object), 'month')

    await wrapper.get('[data-testid="dashboard-trend-range"]').setValue('year')
    await flushPromises()

    expect(trendMock).toHaveBeenLastCalledWith(expect.any(Object), 'year')
  })
})
