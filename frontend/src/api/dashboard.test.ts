import { AxiosError, type AxiosAdapter, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { http } from './http'
import {
  changeRateText,
  dashboardParams,
  fetchJobDemand,
  fetchJobDetails,
  fetchJobTrend,
  type DashboardFilter,
  type JobDemandCard
} from './dashboard'

/**
 * T177：前端 dashboard API 测试（筛选参数、Result 解包、错误 traceId、"无法计算"文案）。
 * 依据：spec.md#REQ-12、AC-14；plan.md#3.3 唯一 HTTP 出口、#3.2 看板接口。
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

const FILTER: DashboardFilter = {
  periodType: 'QUARTER',
  periodValue: '2026Q3',
  region: '江苏省',
  industry: '互联网',
  jobFamily: 'SOFTWARE_RD'
}

const CARD: JobDemandCard = {
  totalJobs: 1200,
  yoy: { computable: true, percent: 20.0 },
  periodOverPeriod: { computable: false, percent: null },
  trend: [{ label: '07-01', count: 10 }],
  dataScopeLabel: '去重职位数'
}

describe('dashboard api', () => {
  it('AC-14 岗位需求卡：GET /dashboard/job-demand 携带周期与三维筛选参数', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(
      200,
      { code: '0', message: '操作成功', data: CARD, traceId: 'trace-card' },
      captured
    )

    const card = await fetchJobDemand(FILTER)

    expect(card).toEqual(CARD)
    expect(captured.config?.url).toBe('/dashboard/job-demand')
    expect(captured.config?.method).toBe('get')
    expect(captured.config?.params).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
  })

  it('AC-14 空筛选维度不下发空字符串参数（区域/行业/岗位族可缺省）', () => {
    expect(
      dashboardParams({ periodType: 'YEAR', periodValue: '2026', region: '', industry: '', jobFamily: '' })
    ).toEqual({ periodType: 'YEAR', periodValue: '2026' })
  })

  it('AC-35 岗位需求趋势：按下发月/年视图并携带筛选参数', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(
      200,
      {
        code: '0',
        message: '操作成功',
        data: { view: 'year', series: [], summaries: [], dataScopeLabel: '月度有效职位数' },
        traceId: 'trace-trend'
      },
      captured
    )

    const trend = await fetchJobTrend(FILTER, 'year')

    expect(trend.view).toBe('year')
    expect(captured.config?.url).toBe('/dashboard/job-trend')
    expect(captured.config?.params).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD',
      view: 'year'
    })
  })

  it('AC-37 岗位需求明细：携带分页参数', async () => {
    const captured: Captured = {}
    http.defaults.adapter = respond(
      200,
      { code: '0', message: '操作成功', data: { records: [], total: 0 }, traceId: 'trace-detail' },
      captured
    )

    await fetchJobDetails(FILTER, 2, 5)

    expect(captured.config?.url).toBe('/dashboard/job-details')
    expect(captured.config?.params).toEqual({
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      region: '江苏省',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD',
      page: 2,
      size: 5
    })
  })

  it('AC-14 后端错误保留语义化 code 与 traceId', async () => {
    http.defaults.adapter = respond(503, {
      code: 'SERVICE_UNAVAILABLE',
      message: '依赖服务暂不可用',
      data: null,
      traceId: 'trace-503'
    })

    await expect(fetchJobDemand(FILTER)).rejects.toMatchObject({
      code: 'SERVICE_UNAVAILABLE',
      httpStatus: 503,
      traceId: 'trace-503'
    })
  })

  it('AC-14 yoyComputable=false 映射为“无法计算”，可计算保留 1 位小数百分比', () => {
    expect(changeRateText({ computable: false, percent: null })).toBe('无法计算')
    expect(changeRateText(null)).toBe('无法计算')
    expect(changeRateText({ computable: true, percent: 12.34 })).toBe('12.3%')
    expect(changeRateText({ computable: true, percent: -5 })).toBe('-5.0%')
  })
})
