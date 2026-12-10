import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  convertInsightToSuggestion,
  countText,
  fetchAnalysisKpi,
  fetchJobStructure,
  fetchSkillJobMatrix,
  fetchSkillTrend,
  percentText,
  type AnalysisKpi,
  type JobStructure,
  type SkillJobMatrix,
  type SkillTrend
} from '../api/analysis'
import { ApiError } from '../types/api'
import { defaultPeriodValue } from './dashboard'
import { useAnalysisStore } from './analysis'

/**
 * T237：前端 analysis store 测试（筛选应用/重置、KPI 与 Tab 联动、缺失数据显式态、下钻带参解析）。
 * 依据：spec.md#REQ-39、REQ-41~43、AC-41~44；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

vi.mock('../api/analysis', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/analysis')>()
  return {
    ...actual,
    fetchAnalysisKpi: vi.fn(),
    fetchJobStructure: vi.fn(),
    fetchSkillTrend: vi.fn(),
    fetchSkillJobMatrix: vi.fn(),
    convertInsightToSuggestion: vi.fn()
  }
})

const kpiMock = vi.mocked(fetchAnalysisKpi)
const jobStructureMock = vi.mocked(fetchJobStructure)
const skillTrendMock = vi.mocked(fetchSkillTrend)
const matrixMock = vi.mocked(fetchSkillJobMatrix)
const insightMock = vi.mocked(convertInsightToSuggestion)

const KPI: AnalysisKpi = {
  jobDemand: {
    totalJobs: 1200,
    yoy: { computable: true, percent: 20.0 },
    periodOverPeriod: { computable: false, percent: null },
    trend: [],
    dataScopeLabel: '去重职位数'
  },
  skillHeat: { avgHeatIndex: 45.6, risingTagCount: 3, fallingTagCount: 1, distinctTagCount: 10 },
  aiCollab: {
    totalRatioPercent: null,
    subtypes: [],
    yoyPp: { computable: false, pp: null },
    dataScopeLabel: '去重职位数'
  },
  enterpriseCoverage: {
    companyCount: 0,
    newCompanyCount: 0,
    cityCount: 0,
    targetCompanyTotal: 0,
    matchedTargetCompanyCount: 0,
    targetCoveragePercent: null,
    dataScopeLabel: '去重职位数'
  },
  jobCategory: { totalCategoryCount: 0, newCategoryCount: 0 },
  recruitCycle: { averageDays: null },
  courseCoverage: { coveragePercent: null, coveredJobCount: 0, labeledJobCount: 0, note: null },
  supplyDemand: { computable: false, ratio: null, demandCount: 0, supplyCount: 0, note: null },
  effectiveSampleCount: 1200,
  sampleNote: '时间归属=招聘需求发布时间'
}

const JOB_STRUCTURE: JobStructure = {
  combo: { quarters: [] },
  cityDistribution: {
    topCities: [],
    highestDemandCity: null,
    highestGrowthCity: null,
    highestGrowthPercent: null,
    highestSalaryCity: null,
    highestSalary: null
  },
  jobs: [],
  dataScopeLabel: '去重有效职位数'
}

const SKILL_TREND: SkillTrend = {
  series: [],
  summary: { avgHeatIndex: null, risingTagCount: 0, fallingTagCount: 0, distinctTagCount: 0 },
  details: [],
  dataScopeLabel: '去重有效职位数'
}

const MATRIX: SkillJobMatrix = {
  skills: [],
  jobs: [],
  rows: [],
  insights: [],
  combinations: [],
  dataScopeLabel: '去重有效职位数'
}

beforeEach(() => {
  setActivePinia(createPinia())
  vi.clearAllMocks()
  kpiMock.mockResolvedValue(KPI)
  jobStructureMock.mockResolvedValue(JOB_STRUCTURE)
  skillTrendMock.mockResolvedValue(SKILL_TREND)
  matrixMock.mockResolvedValue(MATRIX)
})

describe('analysis store', () => {
  it('AC-41 筛选应用：周期与城市/行业/岗位族变更后 KPI 与当前 Tab 按新条件请求', async () => {
    const store = useAnalysisStore()
    store.setFilter({ periodType: 'QUARTER', periodValue: '2026Q3', region: '江苏省', industry: '互联网', jobFamily: 'SOFTWARE_RD' })

    await store.load()

    expect(kpiMock).toHaveBeenCalledWith({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
    expect(jobStructureMock).toHaveBeenCalledWith(
      expect.objectContaining({ periodValue: '2026Q3', region: '江苏省' })
    )
    expect(store.kpi).toEqual(KPI)
    expect(store.kpiError).toBeNull()
  })

  it('AC-41 筛选重置：恢复默认季度与不限维度', async () => {
    const store = useAnalysisStore()
    store.setFilter({ periodType: 'YEAR', periodValue: '2026', region: '江苏省', jobFamily: 'SOFTWARE_RD' })

    store.resetFilter()
    await store.load()

    expect(store.filter).toEqual({
      periodType: 'QUARTER',
      periodValue: defaultPeriodValue('QUARTER'),
      region: '',
      industry: '',
      jobFamily: ''
    })
    expect(kpiMock).toHaveBeenLastCalledWith({
      periodType: 'QUARTER',
      periodValue: defaultPeriodValue('QUARTER'),
      region: '',
      industry: '',
      jobFamily: ''
    })
  })

  it('AC-41 Tab 联动：切换技能热度 Tab 仅加载该 Tab 数据，KPI 数据保留', async () => {
    const store = useAnalysisStore()
    await store.load()
    const kpiBefore = store.kpi

    await store.loadTab('skill-trend')

    expect(store.activeTab).toBe('skill-trend')
    expect(skillTrendMock).toHaveBeenCalledTimes(1)
    expect(jobStructureMock).toHaveBeenCalledTimes(1)
    expect(store.kpi).toBe(kpiBefore)
    expect(store.skillTrend).toEqual(SKILL_TREND)
  })

  it('AC-41 技能-岗位 Tab：加载关联矩阵数据', async () => {
    const store = useAnalysisStore()

    await store.loadTab('skill-job')

    expect(matrixMock).toHaveBeenCalledTimes(1)
    expect(store.matrix).toEqual(MATRIX)
  })

  it('AC-41 数据缺失显式：缺失值保持 null，不伪造 0', async () => {
    kpiMock.mockResolvedValue({
      ...KPI,
      skillHeat: { avgHeatIndex: null, risingTagCount: 0, fallingTagCount: 0, distinctTagCount: 0 },
      enterpriseCoverage: { ...KPI.enterpriseCoverage, targetCoveragePercent: null }
    })
    const store = useAnalysisStore()

    await store.load()

    expect(store.kpi?.skillHeat.avgHeatIndex).toBeNull()
    expect(percentText(store.kpi?.skillHeat.avgHeatIndex)).toBe('无法计算')
    expect(percentText(store.kpi?.enterpriseCoverage.targetCoveragePercent)).toBe('无法计算')
    expect(countText(null)).toBe('无数据')
  })

  it('AC-41 加载失败：显式错误态并保留 traceId', async () => {
    kpiMock.mockRejectedValue(
      new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503, 'trace-503')
    )
    const store = useAnalysisStore()

    await store.load()

    expect(store.kpiError).toEqual({
      message: '依赖服务暂不可用，请稍后重试',
      code: 'SERVICE_UNAVAILABLE',
      traceId: 'trace-503'
    })
  })

  it('AC-42 紧缺阈值与岗位/技能下钻：参数随岗位结构请求下发', async () => {
    const store = useAnalysisStore()
    store.setDrill({ scarcityThreshold: 70, jobName: 'Java开发工程师', skillTagId: 3 })

    await store.loadTab('job-structure')

    expect(jobStructureMock).toHaveBeenCalledWith(
      expect.objectContaining({
        scarcityThreshold: 70,
        jobName: 'Java开发工程师',
        skillTagId: 3
      })
    )
  })

  it('AC-40 看板下钻入口：解析路由查询参数并用于请求，非法周期类型忽略', async () => {
    const store = useAnalysisStore()

    store.applyRouteQuery({ periodType: 'MONTH', periodValue: '2026-11' })
    expect(store.filter.periodType).toBe('QUARTER')

    store.applyRouteQuery({
      periodType: 'YEAR',
      periodValue: '2026',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
    await store.load()

    expect(store.filter).toEqual({
      periodType: 'YEAR',
      periodValue: '2026',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
    expect(kpiMock).toHaveBeenLastCalledWith({
      periodType: 'YEAR',
      periodValue: '2026',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
  })

  it('AC-45 关联洞察转建议失败：显式错误态并保留 traceId', async () => {
    insightMock.mockRejectedValue(
      new ApiError('PARAM_INVALID', '无可分析数据，无法转为建议: COURSE-NONE', 400, 'trace-400')
    )
    const store = useAnalysisStore()

    await store.convertInsight('COURSE-NONE')

    expect(store.insightError).toEqual({
      message: '无可分析数据，无法转为建议: COURSE-NONE',
      code: 'PARAM_INVALID',
      traceId: 'trace-400'
    })
  })
})
