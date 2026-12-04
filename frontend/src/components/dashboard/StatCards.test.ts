import { mount } from '@vue/test-utils'
import { describe, expect, it } from 'vitest'
import type { DashboardStatCards } from '../../api/dashboard'
import StatCards from './StatCards.vue'

/**
 * T181：看板 4 张指标卡组件测试（岗位需求总量、技能标签热度、AI 协同岗位占比、数据覆盖企业）。
 * 依据：spec.md#REQ-13、REQ-14、REQ-30、REQ-31、AC-15~18、AC-72；
 * plan.md#3.1 /dashboard 指标卡、#3.3 组件契约。
 */

const CARDS: DashboardStatCards = {
  jobDemand: {
    totalJobs: 1200,
    yoy: { computable: false, percent: null },
    periodOverPeriod: { computable: true, percent: 5.0 },
    trend: [
      { label: '07-01', count: 10 },
      { label: '07-02', count: 14 },
      { label: '07-03', count: 12 }
    ],
    dataScopeLabel: '去重职位数'
  },
  skillHeat: {
    distinctTagCount: 42,
    newTagCount: 6,
    shortageCount: 3,
    monthlyTrend: [
      { label: '2026-07', count: 12 },
      { label: '2026-08', count: 15 },
      { label: '2026-09', count: 18 }
    ]
  },
  aiCollab: {
    totalRatioPercent: 12.5,
    subtypes: [
      { aiCollabType: 'AI_APP_DEV', label: 'AI 应用开发', ratioPercent: 8.0 },
      { aiCollabType: 'AI_TEST_OPS', label: 'AI 辅助测试·运维', ratioPercent: 4.5 }
    ],
    yoyPp: { computable: true, pp: 2.0 },
    dataScopeLabel: '占软件相关岗位'
  },
  enterpriseCoverage: {
    companyCount: 120,
    newCompanyCount: 8,
    cityCount: 9,
    targetCompanyTotal: 200,
    matchedTargetCompanyCount: 125,
    targetCoveragePercent: 62.5,
    dataScopeLabel: '去重企业主体'
  }
}

describe('StatCards', () => {
  it('AC-15~18 渲染 4 张指标卡：均为加载态/空态提供显式占位', async () => {
    const loading = mount(StatCards, { props: { loading: true } })
    expect(loading.get('[data-testid="stat-cards-loading"]').exists()).toBe(true)
    expect(loading.find('[data-testid="stat-card-job-demand"]').exists()).toBe(false)

    const empty = mount(StatCards, { props: { cards: null, empty: true } })
    expect(empty.get('[data-testid="stat-cards-empty"]').text()).toContain('暂无数据')
  })

  it('AC-15 岗位需求总量：去重职位数、同比“无法计算”、环比与按天微折线', () => {
    const wrapper = mount(StatCards, { props: { cards: CARDS } })

    expect(wrapper.get('[data-testid="job-demand-total"]').text()).toBe('1200')
    expect(wrapper.get('[data-testid="job-demand-scope"]').text()).toContain('去重职位数')
    expect(wrapper.get('[data-testid="job-demand-yoy"]').text()).toBe('无法计算')
    expect(wrapper.get('[data-testid="job-demand-pop"]').text()).toBe('5.0%')

    const points = wrapper.get('[data-testid="job-demand-trend"] polyline').attributes('points')
    expect(points?.split(' ')).toHaveLength(3)
  })

  it('AC-16 技能标签热度：去重标签数、新增、紧缺与按月柱图', () => {
    const wrapper = mount(StatCards, { props: { cards: CARDS } })

    expect(wrapper.get('[data-testid="skill-heat-distinct"]').text()).toBe('42')
    expect(wrapper.get('[data-testid="skill-heat-new"]').text()).toBe('6')
    expect(wrapper.get('[data-testid="skill-heat-shortage"]').text()).toBe('3')
    expect(wrapper.findAll('[data-testid="skill-heat-bar"]')).toHaveLength(3)
  })

  it('AC-17/AC-72 AI 协同岗位结构：两子类占比之和=总占比，展示 PP，无进度条与绝对数', () => {
    const wrapper = mount(StatCards, { props: { cards: CARDS } })

    const total = wrapper.get('[data-testid="ai-collab-total"]').text()
    const subtypes = wrapper.findAll('[data-testid="ai-collab-subtype"]')
    expect(total).toBe('12.5%')
    expect(subtypes).toHaveLength(2)
    expect(subtypes[0].text()).toContain('AI 应用开发')
    expect(subtypes[0].text()).toContain('8.0%')
    expect(subtypes[1].text()).toContain('AI 辅助测试·运维')
    expect(subtypes[1].text()).toContain('4.5%')
    expect(parseFloat(total)).toBe(parseFloat('8.0') + parseFloat('4.5'))
    expect(wrapper.get('[data-testid="ai-collab-yoy"]').text()).toBe('+2.0 PP')

    expect(wrapper.find('[data-testid="ai-collab-progress"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="ai-collab-absolute-count"]').exists()).toBe(false)
  })

  it('AC-18 数据覆盖企业：企业数/本季新增/覆盖城市/目标覆盖率；基准缺失显式提示', () => {
    const wrapper = mount(StatCards, { props: { cards: CARDS } })

    expect(wrapper.get('[data-testid="coverage-companies"]').text()).toBe('120')
    expect(wrapper.get('[data-testid="coverage-new"]').text()).toBe('8')
    expect(wrapper.get('[data-testid="coverage-cities"]').text()).toBe('9')
    expect(wrapper.get('[data-testid="coverage-percent"]').text()).toBe('62.5%')

    const missing = mount(StatCards, {
      props: {
        cards: {
          ...CARDS,
          aiCollab: {
            ...CARDS.aiCollab,
            totalRatioPercent: null,
            yoyPp: { computable: false, pp: null }
          },
          enterpriseCoverage: {
            ...CARDS.enterpriseCoverage,
            targetCoveragePercent: null
          }
        }
      }
    })
    expect(missing.get('[data-testid="ai-collab-total"]').text()).toBe('无法计算')
    expect(missing.get('[data-testid="ai-collab-yoy"]').text()).toBe('无法计算')
    expect(missing.get('[data-testid="coverage-percent"]').text()).toBe('基准缺失')
  })

  it('AC-15 年度视图微折线按月 12 个点（粒度由数据决定）', () => {
    const trend = Array.from({ length: 12 }, (_, index) => ({
      label: `2026-${String(index + 1).padStart(2, '0')}`,
      count: index + 1
    }))
    const wrapper = mount(StatCards, {
      props: { cards: { ...CARDS, jobDemand: { ...CARDS.jobDemand, trend } } }
    })

    const points = wrapper.get('[data-testid="job-demand-trend"] polyline').attributes('points')
    expect(points?.split(' ')).toHaveLength(12)
  })
})
