import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { JobTrend, Shortage } from '../../api/dashboard'
import TrendShortage from './TrendShortage.vue'

/**
 * T183：趋势图与紧缺双向组件测试（紧缺部分）。
 * AC-19：课程有、岗位无 / 岗位要、课程无 两个数量分别展示；不可用时显式提示，不显示 0。
 * Implements: spec.md#REQ-15、AC-19；plan.md#3.2 `/dashboard/shortage`。
 */

const SHORTAGE: Shortage = { courseOnlyCount: 3, jobOnlyCount: 7 }

const TREND: JobTrend = {
  view: 'MONTH',
  series: [{ jobFamily: 'SOFTWARE_RD', points: [] }],
  summaries: [],
  dataScopeLabel: '月度有效职位数'
}

describe('TrendShortage', () => {
  it('AC-19 紧缺双向两个数量分别展示', () => {
    const wrapper = mount(TrendShortage, { props: { trend: TREND, shortage: SHORTAGE } })

    expect(wrapper.get('[data-testid="shortage-course-only"]').text()).toBe('3')
    expect(wrapper.get('[data-testid="shortage-job-only"]').text()).toBe('7')
    expect(wrapper.get('[data-testid="shortage-course-only-label"]').text()).toContain('课程有、岗位无')
    expect(wrapper.get('[data-testid="shortage-job-only-label"]').text()).toContain('岗位要、课程无')
  })

  it('AC-19 紧缺数据不可用：显式提示，不伪造 0', () => {
    const wrapper = mount(TrendShortage, { props: { trend: TREND, shortage: null } })

    expect(wrapper.get('[data-testid="shortage-unavailable"]').text()).toContain('暂不可用')
    expect(wrapper.find('[data-testid="shortage-course-only"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="shortage-job-only"]').exists()).toBe(false)
  })

  it('AC-35 容器内展示趋势图（三岗位族多折线由 JobTrendChart 承担）', () => {
    const wrapper = mount(TrendShortage, { props: { trend: TREND, shortage: SHORTAGE } })

    expect(wrapper.find('[data-testid="job-trend-chart"]').exists()).toBe(true)
  })

  it('加载态与空态显式占位', () => {
    const loading = mount(TrendShortage, { props: { loading: true } })
    expect(loading.get('[data-testid="shortage-loading"]').exists()).toBe(true)

    const empty = mount(TrendShortage, { props: { trend: null, shortage: null, empty: true } })
    expect(empty.get('[data-testid="shortage-empty"]').text()).toContain('暂无数据')
  })
})
