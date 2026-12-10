import { mount } from '@vue/test-utils'
import { createMemoryHistory, createRouter } from 'vue-router'
import { describe, expect, it } from 'vitest'
import type { BottomCardsData, DashboardFilter } from '../../api/dashboard'
import BottomCards from './BottomCards.vue'

/**
 * T185：看板底部模块与下钻跳转测试。
 * 技能热度排行（查看全部）、区域 TOP6 与【本地】、岗位需求明细（无紧缺/状态列）、
 * 数据覆盖与质量卡（质量百分比/下载）；跳转携带当前筛选参数。
 * Implements: spec.md#REQ-32/33/35/36、AC-37、AC-38、AC-40、AC-96、AC-97；
 * plan.md#3.1 看板模块、#3.3 前后端联动。
 */

const FILTER: DashboardFilter = {
  periodType: 'QUARTER',
  periodValue: '2026Q3',
  region: '江苏省',
  industry: '互联网',
  jobFamily: 'SOFTWARE_RD'
}

const DATA: BottomCardsData = {
  skillRanking: {
    items: [
      {
        rank: 1,
        tagId: 1,
        tagName: 'Java',
        frequency: 100,
        growthRatePercent: 100.0,
        heatScore: 92.5,
        isNew: false
      },
      {
        rank: 2,
        tagId: 2,
        tagName: 'Python',
        frequency: 50,
        growthRatePercent: 0.0,
        heatScore: 35.0,
        isNew: true
      }
    ],
    topN: 10,
    totalTags: 8
  },
  regionComparison: {
    cities: [
      { city: '上海', jobCount: 100, local: false },
      { city: '苏州', jobCount: 80, local: false },
      { city: '杭州', jobCount: 60, local: false },
      { city: '南京', jobCount: 40, local: true },
      { city: '无锡', jobCount: 20, local: false },
      { city: '合肥', jobCount: 10, local: false }
    ],
    maxMinRatio: 10.0,
    coreCity: '上海',
    dataScopeLabel: '去重有效职位数'
  },
  jobDetails: {
    total: 12,
    records: [
      {
        jobName: 'Java开发',
        jobFamily: '软件研发',
        demandCount: 100,
        yoy: { computable: true, percent: 25.0 },
        coreSkills: ['Java', 'Spring', 'MySQL'],
        shortageIndex: 92,
        shortageStatus: '紧缺'
      },
      {
        jobName: '测试工程师',
        jobFamily: '测试运维',
        demandCount: 40,
        yoy: { computable: false, percent: null },
        coreSkills: ['Selenium'],
        shortageIndex: 55,
        shortageStatus: '平稳'
      }
    ]
  },
  dataQuality: {
    subtitle: '数据来源：导入 · 最近导入 10:30',
    channels: [
      { channel: '人工导入', batchCount: 3, recordCount: 100 },
      { channel: '采集任务', batchCount: 2, recordCount: 50 },
      { channel: '手工补录', batchCount: 4, recordCount: 7 }
    ],
    formalRecordCount: 100,
    softwareJobCount: 62,
    qualityScorePercent: 62.0,
    recentImports: [
      { id: 1, fileName: '岗位数据.xlsx', status: 'COMPLETED', createdAt: '2026-12-02T10:30:00' },
      { id: 2, fileName: '招聘数据.xlsx', status: 'ANALYZING', createdAt: '2026-12-02T11:00:00' }
    ],
    qualityReportDownloadUrl: '/api/v1/data/reports/data-quality'
  }
}

async function mountCards(props: Record<string, unknown> = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/dashboard', name: 'dashboard', component: { template: '<div />' } },
      { path: '/analysis', name: 'analysis', component: { template: '<div />' } }
    ]
  })
  await router.push('/dashboard')
  await router.isReady()
  return mount(BottomCards, {
    props: { data: DATA, filter: FILTER, ...props },
    global: { plugins: [router] }
  })
}

function decodedHref(wrapper: Awaited<ReturnType<typeof mountCards>>, testId: string): string {
  return decodeURIComponent(wrapper.get(`[data-testid="${testId}"]`).attributes('href') ?? '')
}

describe('BottomCards', () => {
  it('加载态与空态显式占位', async () => {
    const loading = await mountCards({ loading: true })
    expect(loading.find('[data-testid="bottom-cards-loading"]').exists()).toBe(true)
    expect(loading.find('[data-testid="bottom-card-skill-ranking"]').exists()).toBe(false)

    const empty = await mountCards({ data: null, empty: true })
    expect(empty.get('[data-testid="bottom-cards-empty"]').text()).toContain('暂无数据')
  })

  it('AC-96 技能热度排行：得分/新晋展示，查看全部跳分析页并携带筛选参数', async () => {
    const wrapper = await mountCards()

    const items = wrapper.findAll('[data-testid="skill-ranking-item"]')
    expect(items).toHaveLength(2)
    expect(items[0].text()).toContain('Java')
    expect(items[0].text()).toContain('92.5')
    expect(items[0].text()).toContain('+100.0%')
    expect(items[1].find('[data-testid="skill-ranking-growth"]').exists()).toBe(false)
    expect(items[1].get('[data-testid="skill-ranking-new"]').text()).toBe('新晋')

    const href = decodedHref(wrapper, 'skill-ranking-view-all')
    expect(href).toContain('/analysis')
    expect(href).toContain('periodValue=2026Q3')
    expect(href).toContain('region=江苏省')
    expect(href).toContain('industry=互联网')
    expect(href).toContain('jobFamily=SOFTWARE_RD')
  })

  it('AC-96 技能热度排行：无数据时显式占位', async () => {
    const wrapper = await mountCards({
      data: {
        ...DATA,
        skillRanking: { ...DATA.skillRanking, items: [] }
      }
    })

    expect(wrapper.get('[data-testid="skill-ranking-empty"]').text()).toContain('暂无技能热度数据')
  })

  it('AC-97 区域对比：TOP6 城市、【本地】高亮、极差倍数与需求核心', async () => {
    const wrapper = await mountCards()

    expect(wrapper.findAll('[data-testid="region-city"]')).toHaveLength(6)
    const local = wrapper.findAll('[data-testid="region-local"]')
    expect(local).toHaveLength(1)
    expect(local[0].text()).toBe('本地')
    expect(wrapper.get('[data-testid="region-local"]').element.closest('[data-testid="region-city"]')?.textContent)
      .toContain('南京')
    expect(wrapper.get('[data-testid="region-conclusion"]').text())
      .toContain('极差 10.0 倍')
    expect(wrapper.get('[data-testid="region-conclusion"]').text()).toContain('上海')
  })

  it('AC-97 城市下钻跳转携带城市参数', async () => {
    const wrapper = await mountCards()
    const hrefs = wrapper.findAll('[data-testid="region-city-link"]')
      .map((link) => decodeURIComponent(link.attributes('href') ?? ''))

    expect(hrefs[3]).toContain('city=南京')
    expect(hrefs[3]).toContain('periodValue=2026Q3')
  })

  it('AC-37 岗位需求明细：岗位族、同比无法计算、不展示紧缺指数与状态列', async () => {
    const wrapper = await mountCards()

    const rows = wrapper.findAll('[data-testid="job-detail-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0].text()).toContain('Java开发')
    expect(rows[0].text()).toContain('软件研发')
    expect(rows[0].text()).toContain('100')
    expect(rows[0].text()).toContain('25.0%')
    expect(rows[0].find('[data-testid="job-detail-shortage"]').exists()).toBe(false)
    expect(rows[0].find('[data-testid="job-detail-status"]').exists()).toBe(false)
    expect(rows[1].get('[data-testid="job-detail-yoy"]').text()).toBe('无法计算')
    expect(wrapper.text()).not.toContain('紧缺指数')
  })

  it('AC-37 岗位需求明细分页：下一页/上一页触发分页事件', async () => {
    const wrapper = await mountCards()

    expect(wrapper.get('[data-testid="job-detail-page-text"]').text()).toContain('第 1 / 3 页')
    await wrapper.get('[data-testid="job-detail-next-page"]').trigger('click')
    expect(wrapper.emitted('job-page-change')?.[0]).toEqual([2])

    await wrapper.setProps({ jobPage: 2 })
    await wrapper.get('[data-testid="job-detail-prev-page"]').trigger('click')
    expect(wrapper.emitted('job-page-change')?.[1]).toEqual([1])
  })

  it('AC-38 数据覆盖与质量卡：导入渠道、质量百分比与报告下载入口', async () => {
    const wrapper = await mountCards()

    expect(wrapper.get('[data-testid="quality-subtitle"]').text())
      .toContain('数据来源：导入 · 最近导入 10:30')
    expect(wrapper.findAll('[data-testid="quality-channel"]')).toHaveLength(3)
    expect(wrapper.findAll('.quality-bar-fill')).toHaveLength(3)
    expect(wrapper.get('[data-testid="quality-score"]').text()).toBe('62.0%')
    expect(wrapper.get('[data-testid="quality-download"]').attributes('href')).toBe('#')
    expect(wrapper.get('[data-testid="quality-download"]').text()).toContain('下载数据质量报告')
  })

  it('AC-38 数据覆盖与质量卡：最近导入任务展示文件名与状态', async () => {
    const wrapper = await mountCards()

    const imports = wrapper.findAll('[data-testid="recent-import"]')
    expect(imports).toHaveLength(2)
    expect(imports[0].text()).toContain('岗位数据.xlsx')
    expect(imports[0].get('[data-testid="recent-import-status"]').text()).toBe('已完成')
    expect(imports[1].get('[data-testid="recent-import-status"]').text()).toBe('分析中')
  })
})
