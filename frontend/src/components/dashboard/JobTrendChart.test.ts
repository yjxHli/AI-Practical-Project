import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { JobTrend } from '../../api/dashboard'
import JobTrendChart from './JobTrendChart.vue'

/**
 * T183：岗位需求趋势图测试（折线=月度有效职位数存量、悬浮新增/环比、底部各族总量+同比、AI 推断年份）。
 * 依据：spec.md#REQ-29、REQ-11、AC-35；plan.md#3.1 /dashboard 趋势图、#3.3 组件契约。
 */

const TREND: JobTrend = {
  view: 'MONTH',
  series: [
    {
      jobFamily: 'SOFTWARE_RD',
      points: [
        {
          label: '2026-06',
          count: 100,
          newJobs: 10,
          periodOverPeriod: { computable: true, percent: 11.1 },
          predicted: false,
          available: true
        },
        {
          label: '2026-07',
          count: 120,
          newJobs: 20,
          periodOverPeriod: { computable: true, percent: 20.0 },
          predicted: false,
          available: true
        }
      ]
    },
    {
      jobFamily: 'DATA_AI',
      points: [
        {
          label: '2026-06',
          count: 50,
          newJobs: 5,
          periodOverPeriod: { computable: true, percent: 10.0 },
          predicted: false,
          available: true
        },
        {
          label: '2026-07',
          count: 60,
          newJobs: 10,
          periodOverPeriod: { computable: false, percent: null },
          predicted: false,
          available: true
        }
      ]
    },
    {
      jobFamily: 'TEST_OPS',
      points: [
        {
          label: '2026-06',
          count: 30,
          newJobs: 3,
          periodOverPeriod: { computable: true, percent: 5.0 },
          predicted: false,
          available: true
        },
        {
          label: '2026-07',
          count: null,
          newJobs: null,
          periodOverPeriod: { computable: false, percent: null },
          predicted: true,
          available: false
        }
      ]
    }
  ],
  summaries: [
    { jobFamily: 'SOFTWARE_RD', total: 120, yoy: { computable: true, percent: 15.0 } },
    { jobFamily: 'DATA_AI', total: 60, yoy: { computable: false, percent: null } },
    { jobFamily: 'TEST_OPS', total: 30, yoy: { computable: true, percent: -5.0 } }
  ],
  dataScopeLabel: '月度有效职位数'
}

describe('JobTrendChart', () => {
  it('AC-35 加载态与空态显式占位', () => {
    const loading = mount(JobTrendChart, { props: { loading: true } })
    expect(loading.get('[data-testid="job-trend-loading"]').exists()).toBe(true)
    expect(loading.find('[data-testid="job-trend-chart"]').exists()).toBe(false)

    const empty = mount(JobTrendChart, { props: { trend: null, empty: true } })
    expect(empty.get('[data-testid="job-trend-empty"]').text()).toContain('暂无数据')
  })

  it('AC-35 折线为月度有效职位数存量，三岗位族各一条且口径标注可见', () => {
    const wrapper = mount(JobTrendChart, { props: { trend: TREND } })

    expect(wrapper.get('[data-testid="job-trend-scope"]').text()).toContain('月度有效职位数')
    expect(wrapper.findAll('[data-testid="job-trend-series"]')).toHaveLength(3)
    expect(wrapper.findAll('[data-testid="job-trend-point"]')).toHaveLength(5)
  })

  it('AC-35 悬浮数据点显示对比上月新增与环比（基数缺失显式“无法计算”）', async () => {
    const wrapper = mount(JobTrendChart, { props: { trend: TREND } })
    const points = wrapper.findAll('[data-testid="job-trend-point"]')

    await points[0].trigger('mouseenter')
    expect(wrapper.get('[data-testid="job-trend-tooltip-label"]').text()).toBe('2026-06')
    expect(wrapper.get('[data-testid="job-trend-tooltip-count"]').text()).toBe('100')
    expect(wrapper.get('[data-testid="job-trend-tooltip-new"]').text()).toContain('+10')
    expect(wrapper.get('[data-testid="job-trend-tooltip-pop"]').text()).toContain('11.1%')

    await points[3].trigger('mouseenter')
    expect(wrapper.get('[data-testid="job-trend-tooltip-pop"]').text()).toContain('无法计算')
  })

  it('AC-35 底部分岗位族当期总量与同比增速', () => {
    const wrapper = mount(JobTrendChart, { props: { trend: TREND } })
    const summaries = wrapper.findAll('[data-testid="job-trend-summary"]')

    expect(summaries).toHaveLength(3)
    expect(summaries[0].get('[data-testid="job-trend-summary-total"]').text()).toBe('120')
    expect(summaries[0].get('[data-testid="job-trend-summary-yoy"]').text()).toBe('15.0%')
    expect(summaries[1].get('[data-testid="job-trend-summary-yoy"]').text()).toBe('无法计算')
    expect(summaries[2].get('[data-testid="job-trend-summary-yoy"]').text()).toBe('-5.0%')
  })

  it('AC-35 AI 推断年份标注；推断不可用时显式“数据不足”且不伪造 0', () => {
    const wrapper = mount(JobTrendChart, { props: { trend: TREND } })

    expect(wrapper.get('[data-testid="job-trend-predicted"]').text()).toContain('AI 推断')
    expect(wrapper.get('[data-testid="job-trend-tooltip-count"]').text()).toBe('数据不足')
    expect(wrapper.get('[data-testid="job-trend-tooltip-count"]').text()).not.toBe('0')
    expect(wrapper.get('[data-testid="job-trend-tooltip-note"]').text()).toContain('数据不足')
    expect(wrapper.findAll('[data-testid="job-trend-unavailable"]').length).toBeGreaterThan(0)
  })
})
