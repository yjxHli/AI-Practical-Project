import { AxiosError, type AxiosAdapter, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { http } from './http'
import {
  analysisParams,
  convertInsightToSuggestion,
  countText,
  exportAnalysis,
  fetchAnalysisKpi,
  fetchEngineInfo,
  fetchJobStructure,
  fetchSkillJobMatrix,
  fetchSkillTrend,
  jobStructureParams,
  percentText,
  type AnalysisFilter,
  type AnalysisKpi,
  type JobStructure,
  type SkillJobMatrix,
  type SkillTrend
} from './analysis'

/**
 * T237：前端 analysis API 测试（筛选参数、KPI/三 Tab/引擎信息/导出、洞察转建议、“无数据/无法计算”文案）。
 * 依据：spec.md#REQ-39、REQ-41~46、AC-41~46；plan.md#3.3 唯一 HTTP 出口。
 */

const originalAdapter = http.defaults.adapter

interface Captured {
  config?: AxiosRequestConfig
}

function respond(status: number, body: unknown, captured: Captured = {}): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    captured.config = config
    const response: AxiosResponse = {
      data: body,
      status,
      statusText: String(status),
      headers: {},
      config
    }
    if (status >= 200 && status < 300) {
      return response
    }
    throw new AxiosError(`Request failed with status code ${status}`, String(status), config, {}, response)
  }
}

afterEach(() => {
  http.defaults.adapter = originalAdapter
  localStorage.clear()
})

const FILTER: AnalysisFilter = {
  periodType: 'QUARTER',
  periodValue: '2026Q3',
  region: '江苏省',
  industry: '互联网',
  jobFamily: 'SOFTWARE_RD'
}

const KPI: AnalysisKpi = {
  jobDemand: {
    totalJobs: 1200,
    yoy: { computable: true, percent: 20.0 },
    periodOverPeriod: { computable: false, percent: null },
    trend: [{ label: '07-01', count: 10 }],
    dataScopeLabel: '去重职位数'
  },
  skillHeat: { avgHeatIndex: null, risingTagCount: 0, fallingTagCount: 0, distinctTagCount: 0 },
  aiCollab: { totalRatioPercent: null, subtypes: [], yoyPp: { computable: false, pp: null }, dataScopeLabel: '去重职位数' },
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
  combo: { quarters: [{ label: '2026Q1', jobCount: 10, avgSalary: null }] },
  cityDistribution: {
    topCities: [],
    highestDemandCity: null,
    highestGrowthCity: null,
    highestGrowthPercent: null,
    highestSalaryCity: null,
    highestSalary: null
  },
  jobs: [
    {
      jobName: 'Java开发工程师',
      demandCount: 120,
      yoy: { computable: false, percent: null },
      avgSalary: null,
      coreSkills: ['Java', 'Spring'],
      coreSkillTags: [
        { tagId: null, tagName: 'Java' },
        { tagId: null, tagName: 'Spring' }
      ],
      scarcityIndex: 72.5,
      scarcityStatus: '紧缺'
    }
  ],
  dataScopeLabel: '去重有效职位数'
}

const SKILL_TREND: SkillTrend = {
  series: [{ tagId: 1, tagName: 'Java', points: [{ label: '2026Q1', heatIndex: null }] }],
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
  insights: [{ id: 'PAIR-1-2', type: '最强技能组合', title: 'Java + Python', content: '共同岗位数 5' }],
  combinations: [],
  dataScopeLabel: '去重有效职位数'
}

describe('analysis api', () => {
  it('AC-41 KPI：GET /analysis/kpi 携带周期与城市/行业/岗位族筛选', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: KPI, traceId: 't1' }, captured)

    const kpi = await fetchAnalysisKpi(FILTER)

    expect(kpi).toEqual(KPI)
    expect(captured.config?.url).toBe('/analysis/kpi')
    expect(captured.config?.method).toBe('get')
    expect(captured.config?.params).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
  })

  it('AC-41 空筛选维度不下发空字符串参数', () => {
    expect(analysisParams({ periodType: 'YEAR', periodValue: '2026', region: '', industry: '', jobFamily: '' })).toEqual({
      periodType: 'YEAR',
      periodValue: '2026'
    })
  })

  it('AC-42 岗位需求结构：紧缺阈值/岗位/技能下钻参数同时下发', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: JOB_STRUCTURE, traceId: 't2' }, captured)

    await fetchJobStructure({
      ...FILTER,
      scarcityThreshold: 70,
      jobName: 'Java开发工程师',
      skillTagId: 3
    })

    expect(captured.config?.url).toBe('/analysis/job-structure')
    expect(captured.config?.params).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD',
      scarcityThreshold: '70',
      jobName: 'Java开发工程师',
      skillTagId: '3'
    })
  })

  it('AC-42 未设置下钻条件时仅下发筛选参数', () => {
    expect(jobStructureParams({ periodType: 'QUARTER', periodValue: '2026Q3' })).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3'
    })
  })

  it('AC-43/AC-44 技能热度趋势与技能-岗位关联接口路径与筛选参数', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: SKILL_TREND, traceId: 't3' }, captured)

    await expect(fetchSkillTrend(FILTER)).resolves.toEqual(SKILL_TREND)
    expect(captured.config?.url).toBe('/analysis/skill-trend')
    expect(captured.config?.params).toMatchObject({ periodValue: '2026Q3', region: '江苏省' })

    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: MATRIX, traceId: 't4' }, captured)
    await expect(fetchSkillJobMatrix(FILTER)).resolves.toEqual(MATRIX)
    expect(captured.config?.url).toBe('/analysis/skill-job-matrix')
  })

  it('AC-46 分析引擎信息：模型版本与样本数缺失时为 null，不伪造', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(
      200,
      { code: '0', message: '操作成功', data: { modelVersion: null, sampleCount: null, status: '就绪' }, traceId: 't5' },
      captured
    )

    await expect(fetchEngineInfo()).resolves.toEqual({ modelVersion: null, sampleCount: null, status: '就绪' })
    expect(captured.config?.url).toBe('/analysis/engine-info')
  })

  it('AC-46 导出分析文件：POST /analysis/exports 返回 xlsx 文件流', async () => {
    const captured: Captured = {}
    const blob = new Blob(['xlsx-bytes'])
    http.defaults.adapter = respond(200, blob, captured)

    const file = await exportAnalysis({
      type: 'JOB_DETAILS',
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '',
      jobFamily: ''
    })

    expect(file).toBe(blob)
    expect(captured.config?.url).toBe('/analysis/exports')
    expect(captured.config?.method).toBe('post')
    expect(captured.config?.responseType).toBe('blob')
    expect(JSON.parse(String(captured.config?.data))).toMatchObject({ type: 'JOB_DETAILS', periodValue: '2026Q3' })
  })

  it('AC-45 关联洞察转建议：POST /analysis/insights/{id}/to-suggestion（路径编码）', async () => {
    const captured: Captured = {}
    const item = {
      id: 9,
      adjNo: 'ADJ-20261130-009',
      type: '知识技能点',
      priority: '高',
      description: '新增技能点：大模型',
      dataTags: ['大模型'],
      source: '岗位与技能分析',
      confidence: null,
      status: '待确认',
      owner: '',
      targetGrade: '',
      impact: '',
      version: 1
    }
    http.defaults.adapter = respond(200, { code: '0', message: '操作成功', data: item, traceId: 't6' }, captured)

    await expect(convertInsightToSuggestion('COURSE-大模型')).resolves.toEqual(item)
    expect(captured.config?.url).toBe(`/analysis/insights/${encodeURIComponent('COURSE-大模型')}/to-suggestion`)
    expect(captured.config?.method).toBe('post')
  })

  it('AC-41 缺失数值显式文案：百分比缺失为“无法计算”，数量缺失为“无数据”', () => {
    expect(percentText(null)).toBe('无法计算')
    expect(percentText(undefined)).toBe('无法计算')
    expect(percentText(66.66)).toBe('66.7%')
    expect(countText(null)).toBe('无数据')
    expect(countText(0)).toBe('0')
  })
})
