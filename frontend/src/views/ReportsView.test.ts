import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  addReviewOpinion,
  createReport,
  fetchAchievements,
  fetchAnnualStats,
  generateAnnualConclusions,
  fetchReportDetail,
  fetchReports,
  fetchReviewOpinions,
  fetchReviewProgress,
  fetchThreeYear,
  initiateReportReview,
  submitReportReview,
  type AchievementItem,
  type AnnualStats,
  type ReportDetail,
  type ReportItem,
  type ReportPage,
  type ReviewProgress,
  type ReviewOpinion,
  type ThreeYearStats
} from '../api/reports'
import { fetchSuggestions } from '../api/suggestions'
import { ROLES } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import ReportsView from './ReportsView.vue'

/**
 * T254：前端报告与成果页测试（AC-32/60/61/62/63/64）。
 * 报告库与状态、在线阅读、编制入口、年度统计与跳转、近三年成效、评审进度与专家意见、成果台账；
 * 审计员只读无修改入口。
 * Implements: spec.md#REQ-26、REQ-58~62；plan.md#3.1 /reports。
 */

const { pushMock } = vi.hoisted(() => ({ pushMock: vi.fn() }))

vi.mock('vue-router', () => ({ useRouter: () => ({ push: pushMock }) }))

vi.mock('../api/suggestions', () => ({ fetchSuggestions: vi.fn() }))

vi.mock('../api/reports', () => ({
  fetchReports: vi.fn(),
  createReport: vi.fn(),
  fetchReportDetail: vi.fn(),
  fetchAnnualStats: vi.fn(),
  generateAnnualConclusions: vi.fn(),
  fetchThreeYear: vi.fn(),
  fetchReviewProgress: vi.fn(),
  submitReportReview: vi.fn(),
  initiateReportReview: vi.fn(),
  fetchReviewOpinions: vi.fn(),
  addReviewOpinion: vi.fn(),
  fetchAchievements: vi.fn()
}))

const reportsMock = vi.mocked(fetchReports)
const createMock = vi.mocked(createReport)
const detailMock = vi.mocked(fetchReportDetail)
const annualMock = vi.mocked(fetchAnnualStats)
const generateConclusionsMock = vi.mocked(generateAnnualConclusions)
const threeYearMock = vi.mocked(fetchThreeYear)
const progressMock = vi.mocked(fetchReviewProgress)
const reportReviewMock = vi.mocked(submitReportReview)
const initiateReviewMock = vi.mocked(initiateReportReview)
const opinionsMock = vi.mocked(fetchReviewOpinions)
const addOpinionMock = vi.mocked(addReviewOpinion)
const achievementsMock = vi.mocked(fetchAchievements)
const suggestionsMock = vi.mocked(fetchSuggestions)

const REPORT_ITEM: ReportItem = {
  id: 1,
  reportCode: 'RPT-20261130-001',
  reportName: '2026年度人才需求分析报告',
  format: 'PDF',
  status: 'REVIEWING',
  statusLabel: '评审中',
  versionTag: 'BRIEFING',
  versionLabel: '汇报版',
  summary: '年度人才需求与技能热度分析',
  coverPeriod: '2026年度',
  pageCount: 12,
  fileSize: 2048,
  createdAt: '2026-11-30T09:00:00'
}

const REPORT_PAGE: ReportPage = { records: [REPORT_ITEM], total: 1 }

const DETAIL: ReportDetail = {
  ...REPORT_ITEM,
  cover: {
    title: REPORT_ITEM.reportName,
    period: '2026年度',
    version: '汇报版',
    generatedAt: '2026-11-30T09:00:00'
  },
  catalog: ['封面', '摘要', '年度统计', '建设成效', '评审与归档'],
  metricCards: [
    { label: '页数', value: '12' },
    { label: '文件大小', value: '2.0 KB' },
    { label: '评审阶段', value: '评审中' },
    { label: '专家意见', value: '1' }
  ]
}

const ANNUAL: AnnualStats = {
  year: new Date().getFullYear(),
  suggestionExecution: { percent: 75, numerator: 3, denominator: 4 },
  courseUpdateCompletion: { percent: 60, numerator: 6, denominator: 10 },
  practiceProject: { yearlyCompleted: 2, cumulative: 5, resourceCompletenessPercent: 80 },
  conclusions: [
    {
      conclusion: '课程内容与产业需求匹配度持续提升',
      supportMetric: '课程更新完成率 60.0%',
      jumpRef: '/analysis'
    }
  ]
}

const THREE_YEAR: ThreeYearStats = {
  startYear: 2024,
  endYear: 2026,
  years: [
    { year: 2024, updatedCourseCount: 3, newPracticeProjectCount: 1, skillPointCoveragePercent: 60 },
    { year: 2025, updatedCourseCount: 4, newPracticeProjectCount: 2, skillPointCoveragePercent: 70 },
    { year: 2026, updatedCourseCount: 5, newPracticeProjectCount: 1, skillPointCoveragePercent: 80 }
  ],
  totals: { updatedCourseCount: 12, newPracticeProjectCount: 4, skillPointCoveragePercent: 70 }
}

const PROGRESS: ReviewProgress = {
  expertCount: 3,
  opinionDeadline: '2026-12-05',
  viewed: true,
  stages: [
    {
      reportReviewStage: '院内汇总与初审',
      reviewStatus: '已完成',
      reviewTime: '2026-11-20 10:00:00',
      reviewer: '张三',
      opinion: null
    },
    {
      reportReviewStage: '外部专家评审',
      reviewStatus: '进行中',
      reviewTime: null,
      reviewer: '李四',
      opinion: null
    }
  ]
}

const OPINIONS: ReviewOpinion[] = [
  { expertName: '张教授', opinionText: '结论清晰', recordedAt: '2026-11-30 10:00:00' }
]

const ACHIEVEMENTS: AchievementItem[] = [
  {
    category: 'COURSE_CONTENT',
    categoryLabel: '课程内容',
    achievementName: '课程内容更新',
    yearlyCompleted: 6,
    cumulative: 10,
    responsibleOrg: '教务处',
    progressPct: 60,
    achStatus: '进行中'
  }
]

const EMPTY_PROGRESS: ReviewProgress = {
  expertCount: null,
  opinionDeadline: null,
  viewed: false,
  stages: []
}

async function mountView(
  role: string = ROLES.DATA_ANALYST,
  permissions: string[] = [],
  progress: ReviewProgress = PROGRESS
): Promise<VueWrapper> {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role, permissions, dataScope: '全校', city: '南京' }
  auth.token = 'jwt-token'

  reportsMock.mockResolvedValue(REPORT_PAGE)
  detailMock.mockResolvedValue(DETAIL)
  annualMock.mockResolvedValue(ANNUAL)
  threeYearMock.mockResolvedValue(THREE_YEAR)
  progressMock.mockResolvedValue(progress)
  opinionsMock.mockResolvedValue(OPINIONS)
  achievementsMock.mockResolvedValue(ACHIEVEMENTS)
  createMock.mockResolvedValue(REPORT_ITEM)
  suggestionsMock.mockResolvedValue({
    stats: {
      total: 0,
      directionCount: 0,
      courseContentCount: 0,
      skillPointCount: 0,
      highPriorityCount: 0,
      directionNewCount: 0,
      directionOptimizeCount: 0,
      courseNewCount: 0,
      courseRefactorCount: 0
    },
    items: []
  })
  addOpinionMock.mockResolvedValue({
    expertName: '王教授',
    opinionText: '建议补充数据来源',
    recordedAt: '2026-12-01 09:00:00'
  })

  const wrapper = mount(ReportsView, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ReportsView 报告与成果', () => {
  it('AC-32 报告编制：填写名称后可生成报告并刷新报告库', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="compose-report-name"]').setValue('2026年度人才需求分析报告')
    await wrapper.get('[data-testid="compose-cover-period"]').setValue('2026年度')
    await wrapper.get('[data-testid="compose-submit"]').trigger('submit')
    await flushPromises()

    expect(createMock).toHaveBeenCalledWith(
      expect.objectContaining({
        reportName: '2026年度人才需求分析报告',
        format: 'PDF',
        versionTag: 'BRIEFING',
        sourceType: 'TEMPLATE',
        templateType: 'ANNUAL',
        coverPeriod: '2026年度',
        pageCount: 12
      })
    )
    expect(reportsMock).toHaveBeenCalledTimes(2)
  })

  it('AC-63 报告评审：当前阶段通过后调用评审接口并关闭弹窗', async () => {
    const wrapper = await mountView(ROLES.MAJOR_LEADER, ['报告审阅'])
    expect(wrapper.find('[data-testid="report-review-actions"]').exists()).toBe(true)

    await wrapper.get('[data-testid="report-review-approve"]').trigger('click')
    expect(wrapper.find('[data-testid="report-review-modal"]').exists()).toBe(true)
    reportReviewMock.mockResolvedValue(PROGRESS)
    await wrapper.get('[data-testid="report-review-form"]').trigger('submit')
    await flushPromises()

    expect(reportReviewMock).toHaveBeenCalledWith(1, { action: 'APPROVE', opinion: '' })
    expect(wrapper.find('[data-testid="report-review-modal"]').exists()).toBe(false)
  })

  it('AC-63 报告评审驳回：未填写意见时拦截并提示', async () => {
    const wrapper = await mountView(ROLES.MAJOR_LEADER, ['报告审阅'])
    await wrapper.get('[data-testid="report-review-reject"]').trigger('click')
    await wrapper.get('[data-testid="report-review-form"]').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="report-review-error"]').text()).toContain('驳回须填写评审意见')
    expect(reportReviewMock).not.toHaveBeenCalled()
  })

  it('AC-63 历史报告无评审进度：展示发起评审并调用初始化接口', async () => {
    const wrapper = await mountView(ROLES.DATA_ANALYST, ['报告编制'], EMPTY_PROGRESS)
    expect(wrapper.find('[data-testid="report-review-initiate"]').exists()).toBe(true)

    initiateReviewMock.mockResolvedValue(PROGRESS)
    await wrapper.get('[data-testid="report-review-initiate"]').trigger('click')
    await flushPromises()

    expect(initiateReviewMock).toHaveBeenCalledWith(1)
  })

  it('AC-63 无报告审阅权限时不展示阶段操作', async () => {
    const wrapper = await mountView(ROLES.AUDITOR, [])
    expect(wrapper.find('[data-testid="report-review-actions"]').exists()).toBe(false)
  })

  it('AC-63 数据分析员无校领导审阅权限：当前阶段不展示操作', async () => {
    const wrapper = await mountView(ROLES.DATA_ANALYST, ['报告编制'])
    expect(wrapper.find('[data-testid="report-review-actions"]').exists()).toBe(false)
  })

  it('AC-61 数据分析员生成年度关键结论：调用生成接口并原地刷新列表', async () => {
    const wrapper = await mountView()
    generateConclusionsMock.mockResolvedValue([
      { conclusion: '建议执行率稳步提升', supportMetric: '建议执行率 75.0%（3/4）', jumpRef: '/suggestions' },
      { conclusion: '课程更新任务有序推进', supportMetric: '课程更新完成率 60.0%', jumpRef: '/courses' }
    ])

    await wrapper.get('[data-testid="annual-conclusion-generate"]').trigger('click')
    await flushPromises()

    expect(generateConclusionsMock).toHaveBeenCalledWith(new Date().getFullYear())
    const conclusions = wrapper.findAll('[data-testid="annual-conclusion"]')
    expect(conclusions).toHaveLength(2)
    expect(conclusions[0].text()).toContain('建议执行率稳步提升')
    expect(conclusions[1].text()).toContain('课程更新任务有序推进')
  })

  it('AC-61 非数据分析员不展示年度关键结论生成入口', async () => {
    const wrapper = await mountView(ROLES.AUDITOR)
    expect(wrapper.find('[data-testid="annual-conclusion-generate"]').exists()).toBe(false)
  })

  it('AC-32 缺少报告名称时显式提示，不发起编制', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="compose-submit"]').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="compose-error"]').text()).toContain('报告名称')
    expect(createMock).not.toHaveBeenCalled()
  })

  it('AC-60 年度报告主卡、报告库列表与在线阅读：展示状态/大小并可查看封面/目录/指标卡', async () => {
    const wrapper = await mountView()

    const hero = wrapper.get('[data-testid="annual-report-card"]')
    expect(hero.text()).toContain('2026年度人才需求分析报告')
    expect(hero.text()).toContain('RPT-20261130-001')

    const item = wrapper.get('[data-testid="report-item"]')
    expect(item.get('[data-testid="report-status"]').text()).toBe('评审中')
    expect(item.text()).toContain('2.0 KB')

    await item.get('[data-testid="report-open"]').trigger('click')
    await flushPromises()

    expect(detailMock).toHaveBeenCalledWith(1)
    const detail = wrapper.get('[data-testid="report-detail"]')
    expect(detail.get('[data-testid="report-cover"]').text()).toContain('2026年度人才需求分析报告')
    expect(detail.findAll('[data-testid="detail-catalog"]')).toHaveLength(5)
    expect(detail.findAll('[data-testid="detail-metric-card"]')).toHaveLength(4)
    expect(detail.text()).toContain('2.0 KB')
  })

  it('AC-61 年度统计卡与关键结论：展示汇报报告数/执行率/完成率/实践项目并跳转分析依据', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="annual-report-count"]').text()).toContain('1')
    expect(wrapper.get('[data-testid="annual-suggestion-rate"]').text()).toContain('75.0%')
    expect(wrapper.get('[data-testid="annual-course-rate"]').text()).toContain('60.0%')
    expect(wrapper.get('[data-testid="annual-practice"]').text()).toContain('2')
    expect(wrapper.get('[data-testid="annual-resource"]').text()).toContain('80.0%')
    expect(wrapper.get('[data-testid="annual-conclusion"]').text()).toContain('课程内容与产业需求匹配度持续提升')

    await wrapper.get('[data-testid="annual-conclusion-link"]').trigger('click')
    expect(pushMock).toHaveBeenCalledWith('/analysis')
  })

  it('AC-62 近三年建设成效：逐年数据与累计汇总与实际一致', async () => {
    const wrapper = await mountView()

    expect(wrapper.findAll('[data-testid="three-year-row"]')).toHaveLength(3)
    const total = wrapper.get('[data-testid="three-year-total"]')
    expect(total.text()).toContain('12')
    expect(total.text()).toContain('4')
    expect(total.text()).toContain('70.0%')
  })

  it('AC-63 评审进度与专家意见：四级流程可见，专家可录入意见', async () => {
    const wrapper = await mountView()
    await wrapper.get('[data-testid="report-open"]').trigger('click')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="review-stage"]')).toHaveLength(2)
    expect(wrapper.get('[data-testid="report-review"]').text()).toContain('外部专家人数：3')
    expect(wrapper.get('[data-testid="report-review"]').text()).toContain('2026-12-05')

    await wrapper.get('[data-testid="opinion-expert"]').setValue('王教授')
    await wrapper.get('[data-testid="opinion-text"]').setValue('建议补充数据来源')
    await wrapper.get('[data-testid="opinion-submit"]').trigger('submit')
    await flushPromises()

    expect(addOpinionMock).toHaveBeenCalledWith(1, {
      expertName: '王教授',
      opinionText: '建议补充数据来源'
    })
    expect(wrapper.findAll('[data-testid="review-opinion"]')).toHaveLength(2)
  })

  it('AC-64 成果台账：五类成果的本年/累计/责任单位/进度/状态可见', async () => {
    const wrapper = await mountView()

    const rows = wrapper.findAll('[data-testid="achievement-row"]')
    expect(rows).toHaveLength(1)
    expect(rows[0]?.text()).toContain('课程内容')
    expect(rows[0]?.text()).toContain('课程内容更新')
    expect(rows[0]?.text()).toContain('教务处')
    expect(rows[0]?.text()).toContain('60.0%')
    expect(rows[0]?.text()).toContain('进行中')
  })

  it('AC-60/63 审计员只读：无报告编制与专家意见录入入口', async () => {
    const wrapper = await mountView(ROLES.AUDITOR)

    expect(wrapper.find('[data-testid="report-compose"]').exists()).toBe(false)

    await wrapper.get('[data-testid="report-open"]').trigger('click')
    await flushPromises()

    expect(wrapper.find('[data-testid="report-detail"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="opinion-submit"]').exists()).toBe(false)
  })
})
