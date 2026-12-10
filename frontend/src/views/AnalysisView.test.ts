import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  convertInsightToSuggestion,
  exportAnalysis,
  fetchAiInsight,
  fetchAnalysisKpi,
  fetchEngineInfo,
  fetchJobStructure,
  fetchSkillJobMatrix,
  fetchSkillTrend,
  type AiInsight,
  type AnalysisKpi,
  type JobStructure,
  type SkillJobMatrix,
  type SkillTrend
} from '../api/analysis'
import { ApiError } from '../types/api'
import AnalysisView from './AnalysisView.vue'

/**
 * T239：前端分析页测试（4 KPI、四 Tab 框架与切换、紧缺阈值与双向/下钻、洞察转建议、导出、引擎信息、看板入口落位）。
 * 依据：spec.md#REQ-39、REQ-41~46、REQ-72、AC-40~46；plan.md#3.1 /analysis。
 */

const { routeQuery, pushMock } = vi.hoisted(() => ({
  routeQuery: {} as Record<string, string>,
  pushMock: vi.fn()
}))

vi.mock('vue-router', () => ({
  useRoute: () => ({ query: routeQuery }),
  useRouter: () => ({ push: pushMock })
}))

vi.mock('../api/dashboard', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/dashboard')>()
  return {
    ...actual,
    fetchFilterOptions: vi.fn().mockResolvedValue({
      regions: ['上海市', '江苏省', '浙江省', '南京市', '杭州市'],
      industries: ['软件和信息技术', '人工智能'],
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

vi.mock('../api/analysis', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/analysis')>()
  return {
    ...actual,
    fetchAnalysisKpi: vi.fn(),
    fetchJobStructure: vi.fn(),
    fetchSkillTrend: vi.fn(),
    fetchSkillJobMatrix: vi.fn(),
    fetchEngineInfo: vi.fn(),
    exportAnalysis: vi.fn(),
    convertInsightToSuggestion: vi.fn(),
    fetchAiInsight: vi.fn()
  }
})

vi.mock('../api/prediction', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/prediction')>()
  return {
    ...actual,
    fetchPrediction: vi.fn().mockResolvedValue({
      periodType: 'QUARTER',
      targetPeriod: '2026Q4',
      predictedValue: 1500,
      trendDirection: 'UP',
      growthHint: '环比增长 5.0%',
      mape: 8.6,
      mapeWithinThreshold: true,
      mapeNote: '回测 MAPE 8.6%，低于 20% 阈值',
      modelVersion: 'ext-llm-v2.3-demo',
      generatedAt: '2026-12-04 10:00:00'
    })
  }
})

const kpiMock = vi.mocked(fetchAnalysisKpi)
const jobStructureMock = vi.mocked(fetchJobStructure)
const skillTrendMock = vi.mocked(fetchSkillTrend)
const matrixMock = vi.mocked(fetchSkillJobMatrix)
const engineMock = vi.mocked(fetchEngineInfo)
const exportMock = vi.mocked(exportAnalysis)
const insightMock = vi.mocked(convertInsightToSuggestion)
const aiInsightMock = vi.mocked(fetchAiInsight)

const AI_INSIGHT: AiInsight = {
  periodLabel: '2026Q3',
  status: 'OK',
  message: null,
  summary: '技能需求向 AI 工程集中',
  totalJobs: 1200,
  skillTagTotal: 326,
  newSkillCount: 18,
  emergingSkills: [
    { skillName: 'Agent 开发', growthPct: 28.4, warningLevel: '高预警', heatIndex: 79.8 }
  ],
  confidencePct: 94.6,
  confidenceBenchmarkGapPp: 3.1,
  skillChanges: [{ skillName: '大模型应用开发', growthPct: 18.6, heatIndex: 92.4 }]
}

const KPI: AnalysisKpi = {
  jobDemand: {
    totalJobs: 1200,
    yoy: { computable: true, percent: 20.0 },
    periodOverPeriod: { computable: false, percent: null },
    trend: [
      { label: '07-01', count: 10 },
      { label: '07-02', count: 12 }
    ],
    dataScopeLabel: '去重职位数'
  },
  skillHeat: { avgHeatIndex: 45.6, risingTagCount: 3, fallingTagCount: 1, distinctTagCount: 10 },
  aiCollab: {
    totalRatioPercent: null,
    subtypes: [{ aiCollabType: 'AI_APP_DEV', label: 'AI应用开发', ratioPercent: 12.5 }],
    yoyPp: { computable: false, pp: null },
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
  },
  jobCategory: { totalCategoryCount: 86, newCategoryCount: 7 },
  recruitCycle: { averageDays: 18.5 },
  courseCoverage: {
    coveragePercent: 42.5,
    coveredJobCount: 51,
    labeledJobCount: 120,
    note: null
  },
  supplyDemand: {
    computable: true,
    ratio: 2.4,
    demandCount: 1200,
    supplyCount: 500,
    note: '岗位需求 : 人才供给（演示数据）'
  },
  effectiveSampleCount: 1200,
  sampleNote: '时间归属=招聘需求发布时间'
}

const JOB_STRUCTURE: JobStructure = {
  combo: { quarters: [{ label: '2026Q1', jobCount: 100, avgSalary: 12000 }] },
  cityDistribution: {
    topCities: [{ city: '南京', jobCount: 60, sharePercent: 60.0 }],
    highestDemandCity: '南京',
    highestGrowthCity: null,
    highestGrowthPercent: null,
    highestSalaryCity: '南京',
    highestSalary: 16000
  },
  jobs: [
    {
      jobName: 'Java开发工程师',
      demandCount: 120,
      yoy: { computable: true, percent: 12.5 },
      avgSalary: 15000,
      coreSkills: ['Java', 'Spring'],
      coreSkillTags: [
        { tagId: 1, tagName: 'Java' },
        { tagId: 2, tagName: 'Spring' }
      ],
      scarcityIndex: 72.5,
      scarcityStatus: '紧缺'
    }
  ],
  dataScopeLabel: '去重有效职位数'
}

const SKILL_TREND: SkillTrend = {
  series: [{ tagId: 1, tagName: 'Java', points: [{ label: '2026Q1', heatIndex: null }, { label: '2026Q2', heatIndex: 60 }] }],
  summary: { avgHeatIndex: null, risingTagCount: 0, fallingTagCount: 0, distinctTagCount: 1 },
  details: [
    {
      tagId: 1,
      tagName: 'Java',
      heatIndex: null,
      yoy: null,
      relatedJobCount: 10,
      mainJobs: ['Java开发工程师'],
      courseCoverage: null,
      updateHint: null
    }
  ],
  dataScopeLabel: '去重有效职位数'
}

const MATRIX: SkillJobMatrix = {
  skills: [{ tagId: 1, tagName: 'Java' }],
  jobs: ['Java开发工程师'],
  rows: [{ tagId: 1, tagName: 'Java', values: [0.8] }],
  insights: [
    { id: 'PAIR-1-2', type: '最强技能组合', title: 'Java + Python', content: '共同岗位数 5' }
  ],
  combinations: [
    {
      tagId1: 1,
      tagId2: 2,
      combination: 'Java + Python',
      mainJobs: ['Java开发工程师'],
      association: 0.75,
      jobCoveragePercent: 50.0,
      level: '核心能力',
      suggestion: '建议共建课程模块'
    }
  ],
  dataScopeLabel: '去重有效职位数'
}

const SUGGESTION_ITEM = {
  id: 9,
  adjNo: 'ADJ-20261130-009',
  type: '知识技能点',
  priority: '高',
  description: '新增技能点：Java + Python',
  dataTags: ['Java', 'Python'],
  source: '岗位与技能分析',
  confidence: null,
  status: '待确认',
  owner: '',
  targetGrade: '',
  impact: '',
  version: 1
}

async function mountView(): Promise<VueWrapper> {
  const pinia = createPinia()
  setActivePinia(pinia)
  kpiMock.mockResolvedValue(KPI)
  jobStructureMock.mockResolvedValue(JOB_STRUCTURE)
  skillTrendMock.mockResolvedValue(SKILL_TREND)
  matrixMock.mockResolvedValue(MATRIX)
  engineMock.mockResolvedValue({ modelVersion: null, sampleCount: null, status: '就绪' })
  aiInsightMock.mockResolvedValue(AI_INSIGHT)

  const wrapper = mount(AnalysisView, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  Object.keys(routeQuery).forEach((key) => delete routeQuery[key])
})

describe('AnalysisView 岗位与技能分析', () => {
  it('AC-40 看板下钻入口：解析带参查询并按该条件加载 KPI 与 Tab', async () => {
    routeQuery.periodType = 'YEAR'
    routeQuery.periodValue = '2026'
    routeQuery.region = '江苏省'

    const wrapper = await mountView()

    expect(kpiMock).toHaveBeenCalledWith({
      periodType: 'YEAR',
      periodValue: '2026',
      region: '江苏省',
      industry: '',
      jobFamily: ''
    })
    expect(wrapper.get('[data-testid="filter-period-select"]').element).toHaveProperty(
      'value',
      'YEAR:2026'
    )
    expect(wrapper.get('[data-testid="filter-city"]').element).toHaveProperty('value', '江苏省')
  })

  it('AC-41 周期支持近四个季度：路由带入 RECENT_4_QUARTERS 时按滚动四季加载', async () => {
    routeQuery.periodType = 'RECENT_4_QUARTERS'
    routeQuery.periodValue = '2026Q3'

    const wrapper = await mountView()

    expect(kpiMock).toHaveBeenCalledWith(
      expect.objectContaining({ periodType: 'RECENT_4_QUARTERS', periodValue: '2026Q3' })
    )
    expect(wrapper.get('[data-testid="filter-period-select"]').element).toHaveProperty(
      'value',
      'RECENT_4_QUARTERS:2026Q3'
    )
  })

  it('AC-41 4 张 KPI 卡：需求总量/重点岗位类别/平均招聘周期/人才供需比', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="kpi-job-demand"]').text()).toContain('1,200')
    expect(wrapper.get('[data-testid="kpi-job-demand-yoy"]').text()).toBe('20.0%')
    expect(wrapper.get('[data-testid="kpi-job-demand-pop"]').text()).toBe('无法计算')
    expect(wrapper.get('[data-testid="kpi-job-category"]').text()).toBe('86')
    expect(wrapper.get('[data-testid="kpi-job-category-detail"]').text()).toContain('新增 7 类')
    expect(wrapper.get('[data-testid="kpi-recruit-cycle"]').text()).toBe('18.5 天')
    expect(wrapper.get('[data-testid="kpi-recruit-cycle-note"]').text()).toContain('导入时间')
    expect(wrapper.get('[data-testid="kpi-supply-demand"]').text()).toBe('1 : 2.4')
    expect(wrapper.get('[data-testid="kpi-supply-demand-note"]').text()).toContain('人才供给')
    expect(wrapper.get('[data-testid="kpi-supply-demand-detail"]').text()).toContain('需求 1,200')
    expect(wrapper.get('[data-testid="analysis-disclaimer"]').text()).toContain('仅供专业建设参考')
  })

  it('AC-41 四个分析 Tab：切换加载对应数据，含需求预测入口', async () => {
    const wrapper = await mountView()
    expect(jobStructureMock).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="tab-prediction"]').exists()).toBe(true)

    await wrapper.get('[data-testid="tab-skill-trend"]').trigger('click')
    await flushPromises()
    expect(skillTrendMock).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="skill-trend-panel"]').exists()).toBe(true)

    await wrapper.get('[data-testid="tab-skill-job"]').trigger('click')
    await flushPromises()
    expect(matrixMock).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="matrix-panel"]').exists()).toBe(true)

    await wrapper.get('[data-testid="tab-prediction"]').trigger('click')
    await flushPromises()
    expect(wrapper.find('[data-testid="prediction-panel"]').exists()).toBe(true)
  })

  it('AC-42 紧缺指数阈值筛选与岗位/技能双向条件下发', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="analysis-scarcity-threshold"]').setValue('70')
    await wrapper.get('[data-testid="analysis-scarcity-threshold"]').trigger('change')
    await flushPromises()

    expect(jobStructureMock).toHaveBeenLastCalledWith(
      expect.objectContaining({ scarcityThreshold: 70 })
    )

    await wrapper.get('[data-testid="job-structure-row-0"]').trigger('click')
    await flushPromises()

    expect(jobStructureMock).toHaveBeenLastCalledWith(
      expect.objectContaining({ jobName: 'Java开发工程师', scarcityThreshold: 70 })
    )
  })

  it('AC-42 核心技能点击按技能标签下钻（spec v2.54.0）', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="job-skill-tag-0-0"]').trigger('click')
    await flushPromises()

    expect(jobStructureMock).toHaveBeenLastCalledWith(
      expect.objectContaining({ skillTagId: 1 })
    )
  })

  it('AC-42 紧缺指数与状态展示；无数据时显式标注', async () => {
    const wrapper = await mountView()
    const row = wrapper.get('[data-testid="job-structure-row-0"]')
    expect(row.text()).toContain('Java开发工程师')
    expect(row.text()).toContain('72.5')
    expect(row.text()).toContain('紧缺')
  })

  it('AC-42 薪酬走势组合图与城市 TOP6：柱、薪资点与城市占比可见', async () => {
    const wrapper = await mountView()

    expect(wrapper.findAll('[data-testid="combo-bar"]')).toHaveLength(1)
    expect(wrapper.find('[data-testid="combo-salary-point"]').exists()).toBe(true)
    const city = wrapper.get('[data-testid="city-share-item"]')
    expect(city.text()).toContain('南京')
    expect(city.text()).toContain('60.0%')
    expect(wrapper.get('[data-testid="city-highest-salary"]').text()).toContain('南京')
    expect(wrapper.get('[data-testid="city-highest-salary"]').text()).toContain('¥16,000')
  })

  it('AC-43 技能热度趋势：热度/同比缺失显式“无数据/无法计算”，课程覆盖与更新提示为空亦显式', async () => {
    const wrapper = await mountView()
    await wrapper.get('[data-testid="tab-skill-trend"]').trigger('click')
    await flushPromises()

    const row = wrapper.get('[data-testid="skill-trend-row-0"]')
    expect(row.text()).toContain('Java')
    expect(row.text()).toContain('无法计算')
    expect(row.text()).toContain('无数据')
    expect(wrapper.find('[data-testid="skill-trend-chart"]').exists()).toBe(true)
    expect(wrapper.findAll('[data-testid="skill-trend-series"]').length).toBeGreaterThan(0)
  })

  it('AC-43 技能热度序列全部为空时显式提示，不绘制折线', async () => {
    const wrapper = await mountView()
    skillTrendMock.mockResolvedValue({
      ...SKILL_TREND,
      series: [{ tagId: 1, tagName: 'Java', points: [{ label: '2026Q1', heatIndex: null }] }]
    })
    await wrapper.get('[data-testid="tab-skill-trend"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="skill-trend-chart"]').text()).toContain('暂无热度数据')
    expect(wrapper.findAll('[data-testid="skill-trend-series"]')).toHaveLength(0)
  })

  it('AC-44/AC-45 关联洞察转为课程建议：调用转建议接口并展示生成建议编号', async () => {
    insightMock.mockResolvedValue(SUGGESTION_ITEM)
    const wrapper = await mountView()
    await wrapper.get('[data-testid="tab-skill-job"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="matrix-row-0"]').text()).toContain('0.80')
    const heatCell = wrapper.get('[data-testid="matrix-heat-cell"]')
    expect(heatCell.attributes('style')).toMatch(/background:\s*(rgb|#)/)
    expect(wrapper.find('[data-testid="matrix-heat-legend"]').exists()).toBe(true)
    expect(wrapper.get('[data-testid="ability-combination"]').text()).toContain('核心能力')

    await wrapper.get('[data-testid="insight-to-suggestion"]').trigger('click')
    await flushPromises()

    expect(insightMock).toHaveBeenCalledWith('PAIR-1-2')
    expect(wrapper.get('[data-testid="insight-success"]').text()).toContain('ADJ-20261130-009')
  })

  it('AC-45 洞察无数据转建议失败：显式错误提示并保留 traceId', async () => {
    insightMock.mockRejectedValue(
      new ApiError('PARAM_INVALID', '无可分析数据，无法转为建议: COURSE-NONE', 400, 'trace-400')
    )
    const wrapper = await mountView()
    await wrapper.get('[data-testid="tab-skill-job"]').trigger('click')
    await flushPromises()

    await wrapper.get('[data-testid="insight-to-suggestion"]').trigger('click')
    await flushPromises()

    const error = wrapper.get('[data-testid="insight-error"]')
    expect(error.text()).toContain('无可分析数据')
    expect(error.text()).toContain('trace-400')
  })

  it('AC-46 导出三类文件：导出按当前筛选下发类型', async () => {
    exportMock.mockResolvedValue(new Blob(['xlsx']))
    const wrapper = await mountView()

    await wrapper.get('[data-testid="export-JOB_DETAILS"]').trigger('click')
    await flushPromises()

    expect(exportMock).toHaveBeenCalledWith(
      expect.objectContaining({
        type: 'JOB_DETAILS',
        periodType: 'QUARTER',
        periodValue: expect.any(String)
      })
    )
  })
})
