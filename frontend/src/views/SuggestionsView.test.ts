import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  adoptSuggestion,
  fetchAdjustmentImpact,
  fetchAdjustmentWindow,
  fetchSuggestionEvidence,
  fetchSuggestionTask,
  fetchSuggestions,
  generateSuggestions,
  preCheckSuggestion,
  restartAdjustmentWindow,
  startAdjustmentWindow,
  submitWindowReview,
  type AdjustmentImpact,
  type AdjustmentWindow,
  type SuggestionItem,
  type SuggestionList
} from '../api/suggestions'
import { fetchCourseSystems } from '../api/courses'
import { fetchReports, type ReportItem } from '../api/reports'
import { useAuthStore } from '../stores/auth'
import { ROLES } from '../composables/usePermission'
import SuggestionsView from './SuggestionsView.vue'

/**
 * T235：前端建议页测试（生成向导与预估、清单统计/Tab、依据、采纳流转、调整窗口、影响评估）。
 * 依据：spec.md#REQ-19、REQ-21、REQ-47~50、AC-24、AC-26、AC-47~50；plan.md#3.1 /suggestions。
 */

const { pushMock } = vi.hoisted(() => ({ pushMock: vi.fn() }))

vi.mock('vue-router', () => ({ useRouter: () => ({ push: pushMock }) }))

vi.mock('../api/dashboard', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/dashboard')>()
  return {
    ...actual,
    fetchLatestPeriod: vi.fn().mockResolvedValue({
      latestPublishDate: '2026-09-30',
      periodType: 'QUARTER',
      periodValue: '2026Q3'
    })
  }
})

vi.mock('../api/suggestions', () => ({
  preCheckSuggestion: vi.fn(),
  generateSuggestions: vi.fn(),
  fetchSuggestionTask: vi.fn(),
  fetchSuggestions: vi.fn(),
  adoptSuggestion: vi.fn(),
  fetchSuggestionEvidence: vi.fn(),
  fetchAdjustmentWindow: vi.fn(),
  fetchAdjustmentImpact: vi.fn(),
  submitWindowReview: vi.fn(),
  restartAdjustmentWindow: vi.fn(),
  startAdjustmentWindow: vi.fn()
}))

vi.mock('../api/courses', () => ({
  fetchCourseSystems: vi.fn()
}))

vi.mock('../api/reports', () => ({
  fetchReports: vi.fn()
}))

const preCheckMock = vi.mocked(preCheckSuggestion)
const generateMock = vi.mocked(generateSuggestions)
const progressMock = vi.mocked(fetchSuggestionTask)
const listMock = vi.mocked(fetchSuggestions)
const adoptMock = vi.mocked(adoptSuggestion)
const evidenceMock = vi.mocked(fetchSuggestionEvidence)
const windowMock = vi.mocked(fetchAdjustmentWindow)
const impactMock = vi.mocked(fetchAdjustmentImpact)
const reviewMock = vi.mocked(submitWindowReview)
const restartMock = vi.mocked(restartAdjustmentWindow)
const startMock = vi.mocked(startAdjustmentWindow)
const systemsMock = vi.mocked(fetchCourseSystems)
const reportsMock = vi.mocked(fetchReports)

const SYSTEMS = {
  records: [{ id: 1, majorName: '软件工程', academicYear: '2025-2026', versionNo: 'V1', remark: null }],
  total: 1
}

const SKILL_ITEM: SuggestionItem = {
  id: 1,
  adjNo: 'ADJ-20261130-001',
  type: '知识技能点',
  priority: '高',
  description: '新增技能点：Java',
  dataTags: ['Java'],
  source: '岗位技能需求：Java',
  confidence: null,
  status: '待确认',
  owner: '软件学院',
  targetGrade: '2025级',
  impact: '软件工程专业',
  version: 1
}

const DIRECTION_ITEM: SuggestionItem = {
  ...SKILL_ITEM,
  id: 2,
  adjNo: 'ADJ-20261130-002',
  type: '专业方向',
  description: '增设智能软件方向',
  status: '已确认'
}

const LIST: SuggestionList = {
  stats: {
    total: 2,
    directionCount: 1,
    courseContentCount: 0,
    skillPointCount: 1,
    highPriorityCount: 1,
    directionNewCount: 1,
    directionOptimizeCount: 0,
    courseNewCount: 0,
    courseRefactorCount: 0
  },
  items: [SKILL_ITEM, DIRECTION_ITEM]
}

const WINDOW: AdjustmentWindow = {
  windowName: '2026 年度专业调整窗口',
  startDate: '2026-11-01',
  endDate: '2026-12-31',
  currentStage: '课程委员会评审',
  stages: [
    {
      stageOrder: 1,
      reviewLevel: '系初审',
      reviewStatus: '已通过',
      reviewTime: '2026-11-05',
      owner: '软件系',
      pendingCount: 0,
      reviewOpinion: null,
      operator: '1001'
    },
    {
      stageOrder: 2,
      reviewLevel: '课程委员会',
      reviewStatus: '评审中',
      reviewTime: null,
      owner: '教务处',
      pendingCount: 2,
      reviewOpinion: null,
      operator: null
    }
  ]
}

const IMPACT: AdjustmentImpact = {
  courseSystemId: 1,
  academicYear: '2025-2026',
  versionNo: 'V1',
  affectedCourseCount: 12,
  coveredStudentCount: null,
  participatingTeacherCount: null,
  newResourceCount: 3,
  skillPointAlignmentPercent: 66.7,
  resourceCompletenessPercent: null,
  summaryPath: '/reports'
}

const REPORT_OPTION: ReportItem = {
  id: 9,
  reportCode: 'RPT-20261205-001',
  reportName: '2026年度人才需求分析报告',
  format: 'PDF',
  status: 'REVIEWING',
  statusLabel: '评审中',
  versionTag: 'BRIEFING',
  versionLabel: '汇报版',
  summary: null,
  coverPeriod: '2026年度',
  pageCount: 12,
  fileSize: 2048,
  createdAt: '2026-12-05T09:00:00'
}

const EVIDENCE = {
  adjNo: 'ADJ-20261130-001',
  description: '新增技能点：Java',
  accordingTo: ['岗位技能需求频次 Top1'],
  dataTags: ['Java'],
  confidence: 0.86
}

async function mountView(
  permissions: string[] = ['建议审阅确认'],
  role: string = ROLES.MAJOR_LEADER,
  systemPage: { records: typeof SYSTEMS.records; total: number } = SYSTEMS
): Promise<VueWrapper> {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role, permissions, dataScope: '全校', city: '南京' }
  auth.token = 'jwt-token'

  systemsMock.mockResolvedValue(systemPage)
  listMock.mockResolvedValue(LIST)
  windowMock.mockResolvedValue(WINDOW)
  impactMock.mockResolvedValue(IMPACT)
  reportsMock.mockResolvedValue({ records: [REPORT_OPTION], total: 1 })

  const wrapper = mount(SuggestionsView, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

async function openWizard(wrapper: VueWrapper): Promise<void> {
  await wrapper.get('[data-testid="wizard-open"]').trigger('click')
  await flushPromises()
}

describe('SuggestionsView 专业调整建议', () => {
  it('AC-24 生成向导：打开即自动预估，展示预计条数、耗时与样本量', async () => {
    preCheckMock.mockResolvedValue({ estimatedCount: 6, estimatedDurationSeconds: 12, sampleSize: 300 })
    const wrapper = await mountView()
    expect(wrapper.find('[data-testid="wizard-modal"]').exists()).toBe(false)
    await openWizard(wrapper)
    expect(wrapper.find('[data-testid="wizard-modal"]').exists()).toBe(true)

    expect(preCheckMock).toHaveBeenCalledWith({
      academicYear: '2025-2026',
      versionNo: 'V1',
      periodType: 'QUARTER',
      periodValue: '2026Q3',
      scopes: ['DIRECTION', 'COURSE_CONTENT', 'SKILL_POINT'],
      remark: ''
    })
    const estimate = wrapper.get('[data-testid="wizard-estimate"]').text()
    expect(estimate).toContain('6')
    expect(estimate).toContain('12')
    expect(wrapper.get('[data-testid="wizard-sample"]').text()).toContain('300')

    await wrapper.get('[data-testid="wizard-period"]').setValue('RECENT_4_QUARTERS:2026Q3')
    await flushPromises()

    expect(preCheckMock).toHaveBeenLastCalledWith(
      expect.objectContaining({ periodType: 'RECENT_4_QUARTERS', periodValue: '2026Q3' })
    )
  })

  it('AC-24 手动生成：发起任务后展示异步进度，完成时刷新建议清单', async () => {
    const wrapper = await mountView()
    await openWizard(wrapper)
    generateMock.mockResolvedValue({ taskId: 'SUG-1' })
    progressMock.mockResolvedValue({
      taskId: 'SUG-1',
      status: 'COMPLETED',
      progressPercent: 100,
      message: '生成完成',
      createdAt: '2026-11-30T10:00:00'
    })

    await wrapper.get('[data-testid="wizard-form"]').trigger('submit')
    await flushPromises()

    expect(generateMock).toHaveBeenCalled()
    expect(wrapper.get('[data-testid="task-progress"]').text()).toContain('100')
    expect(listMock).toHaveBeenCalledTimes(2)
  })

  it('AC-24 无可选目标课程体系时显式提示，不发起预估', async () => {
    const wrapper = await mountView(['建议审阅确认'], ROLES.MAJOR_LEADER, {
      records: [],
      total: 0
    })
    await openWizard(wrapper)

    await wrapper.get('[data-testid="wizard-form"]').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="wizard-error"]').text()).toContain('目标课程体系')
    expect(preCheckMock).not.toHaveBeenCalled()
  })

  it('AC-47 清单统计卡与类型 Tab：切换专业方向仅展示对应类型建议', async () => {
    const wrapper = await mountView()
    listMock.mockImplementation(async (query = {}) =>
      query.type === 'DIRECTION' ? { stats: LIST.stats, items: [DIRECTION_ITEM] } : LIST
    )

    expect(wrapper.get('[data-testid="stats-total"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="stats-direction"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="stats-skill-point"]').text()).toBe('1')
    expect(wrapper.get('[data-testid="suggestion-kpi"]').text()).toContain('高优先级 1 条')
    expect(wrapper.get('[data-testid="suggestion-kpi"]').text()).toContain('新增 1 · 优化 0')
    expect(wrapper.findAll('[data-testid="suggestion-item"]')).toHaveLength(2)

    await wrapper.get('[data-testid="tab-DIRECTION"]').trigger('click')
    await flushPromises()

    expect(listMock).toHaveBeenLastCalledWith({ type: 'DIRECTION', status: undefined })
    const items = wrapper.findAll('[data-testid="suggestion-item"]')
    expect(items).toHaveLength(1)
    expect(items[0]?.text()).toContain('增设智能软件方向')
  })

  it('AC-47 建议清单分页：每页 5 条，可上一页/下一页', async () => {
    const wrapper = await mountView()
    const sevenItems = Array.from({ length: 7 }, (_, index) => ({
      ...SKILL_ITEM,
      id: index + 1,
      adjNo: `ADJ-20261208-${String(index + 1).padStart(3, '0')}`
    }))
    listMock.mockResolvedValue({ stats: LIST.stats, items: sevenItems })
    await wrapper.get('[data-testid="status-filter"]').setValue('PENDING')
    await flushPromises()

    expect(wrapper.findAll('[data-testid="suggestion-item"]')).toHaveLength(5)
    expect(wrapper.get('[data-testid="suggestion-page-text"]').text()).toContain('第 1 / 2 页')
    expect(wrapper.get('[data-testid="suggestion-page-text"]').text()).toContain('共 7 条')

    await wrapper.get('[data-testid="suggestion-next-page"]').trigger('click')
    expect(wrapper.findAll('[data-testid="suggestion-item"]')).toHaveLength(2)
    expect(wrapper.get('[data-testid="suggestion-page-text"]').text()).toContain('第 2 / 2 页')

    await wrapper.get('[data-testid="suggestion-prev-page"]').trigger('click')
    expect(wrapper.get('[data-testid="suggestion-page-text"]').text()).toContain('第 1 / 2 页')
  })

  it('REQ-47 关联报告筛选：选择报告后按 reportId 重新查询', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="report-filter"]').setValue(9)
    await flushPromises()

    expect(listMock).toHaveBeenLastCalledWith({ type: undefined, status: undefined, reportId: 9 })
  })

  it('AC-48 查看依据：展示依据说明与数据依据，置信度已补充时展示，并可跳转完整分析依据', async () => {
    evidenceMock.mockResolvedValue(EVIDENCE)
    const wrapper = await mountView()

    await wrapper.get('[data-testid="view-evidence"]').trigger('click')
    await flushPromises()

    expect(evidenceMock).toHaveBeenCalledWith(1)
    const panel = wrapper.get('[data-testid="suggestion-evidence"]')
    expect(panel.text()).toContain('岗位技能需求频次 Top1')
    expect(panel.text()).toContain('Java')
    expect(panel.text()).toContain('0.86')

    await wrapper.get('[data-testid="evidence-analysis-link"]').trigger('click')
    expect(pushMock).toHaveBeenCalledWith('/analysis')
  })

  it('AC-26 专业负责人逐条采纳：仅该条状态变为已确认，其余条目不变', async () => {
    adoptMock.mockResolvedValue({ ...SKILL_ITEM, status: '已确认', version: 2 })
    const wrapper = await mountView()

    await wrapper.get('[data-testid="adopt-suggestion"]').trigger('click')
    await flushPromises()

    expect(adoptMock).toHaveBeenCalledWith(1)
    const items = wrapper.findAll('[data-testid="suggestion-item"]')
    expect(items[0]?.text()).toContain('已确认')
    expect(items[1]?.text()).toContain('已确认')
    expect(wrapper.find('[data-testid="adopt-error"]').exists()).toBe(false)
  })

  it('AC-26 其他角色只读：不展示采纳入口', async () => {
    const wrapper = await mountView([], ROLES.TEACHER)

    expect(wrapper.find('[data-testid="adopt-suggestion"]').exists()).toBe(false)
    expect(wrapper.findAll('[data-testid="view-evidence"]')).toHaveLength(2)
  })

  it('AC-49 调整窗口与评审进度：展示起止时间、当前阶段与各级状态/负责人/待确认数', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="window-name"]').text()).toContain('2026 年度专业调整窗口')
    expect(wrapper.get('[data-testid="window-period"]').text()).toContain('2026-11-01')
    expect(wrapper.get('[data-testid="window-current-stage"]').text()).toContain('课程委员会评审')
    const stages = wrapper.findAll('[data-testid="review-stage"]')
    expect(stages).toHaveLength(2)
    expect(stages[1]?.text()).toContain('教务处')
    expect(stages[1]?.text()).toContain('2')
  })

  it('AC-49 当前阶段可通过评审并刷新进度与审批信息', async () => {
    const wrapper = await mountView()
    expect(wrapper.findAll('[data-testid="review-actions"]')).toHaveLength(1)

    await wrapper.get('[data-testid="review-approve"]').trigger('click')
    expect(wrapper.find('[data-testid="review-modal"]').exists()).toBe(true)

    reviewMock.mockResolvedValue({
      ...WINDOW,
      currentStage: '评审完成',
      stages: WINDOW.stages.map((stage) =>
        stage.stageOrder === 2
          ? {
              ...stage,
              reviewStatus: '已通过',
              reviewTime: '2026-12-08 10:00:00',
              operator: '1001',
              reviewOpinion: '同意'
            }
          : stage
      )
    })
    await wrapper.get('[data-testid="review-opinion-input"]').setValue('同意')
    await wrapper.get('[data-testid="review-form"]').trigger('submit')
    await flushPromises()

    expect(reviewMock).toHaveBeenCalledWith({ stageOrder: 2, action: 'APPROVE', opinion: '同意' })
    expect(wrapper.find('[data-testid="review-modal"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="adjustment-window"]').text()).toContain('评审完成')
    expect(wrapper.get('[data-testid="adjustment-window"]').text()).toContain('意见：同意')
  })

  it('AC-49 驳回未填意见时拦截并提示，不发起请求', async () => {
    const wrapper = await mountView()
    await wrapper.get('[data-testid="review-reject"]').trigger('click')
    await wrapper.get('[data-testid="review-form"]').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[data-testid="review-error"]').text()).toContain('驳回须填写评审意见')
    expect(reviewMock).not.toHaveBeenCalled()
  })

  it('AC-49 发起新评审：填写主题后创建新窗口并替换评审卡主题', async () => {
    const wrapper = await mountView()
    expect(wrapper.find('[data-testid="window-start"]').exists()).toBe(true)

    await wrapper.get('[data-testid="window-start"]').trigger('click')
    expect(wrapper.find('[data-testid="window-start-modal"]').exists()).toBe(true)
    const theme = '课程内容更新（团队协作）：岗位需求上升且课程未覆盖，建议优先新增相关技能点'
    await wrapper.get('[data-testid="window-start-name"]').setValue(theme)
    startMock.mockResolvedValue({
      ...WINDOW,
      windowName: theme,
      currentStage: '系初审',
      stages: WINDOW.stages.map((stage, index) => ({
        ...stage,
        reviewStatus: index === 0 ? '进行中' : '待评审',
        reviewTime: null
      }))
    })
    await wrapper.get('[data-testid="window-start-form"]').trigger('submit')
    await flushPromises()

    expect(startMock).toHaveBeenCalledWith({
      windowName: theme,
      startDate: '2026-11-01',
      endDate: '2026-12-31'
    })
    expect(wrapper.find('[data-testid="window-start-modal"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="window-name"]').text()).toContain('团队协作')
  })

  it('AC-49 重新发起评审：确认后调用重置接口并刷新进度', async () => {
    const wrapper = await mountView()
    expect(wrapper.find('[data-testid="window-restart"]').exists()).toBe(true)

    await wrapper.get('[data-testid="window-restart"]').trigger('click')
    expect(wrapper.find('[data-testid="window-restart-modal"]').exists()).toBe(true)
    restartMock.mockResolvedValue({
      ...WINDOW,
      currentStage: '系初审',
      stages: WINDOW.stages.map((stage, index) => ({
        ...stage,
        reviewStatus: index === 0 ? '进行中' : '待评审',
        reviewTime: null,
        reviewOpinion: null,
        operator: null
      }))
    })
    await wrapper.get('[data-testid="window-restart-confirm"]').trigger('click')
    await flushPromises()

    expect(restartMock).toHaveBeenCalledTimes(1)
    expect(wrapper.find('[data-testid="window-restart-modal"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="window-current-stage"]').text()).toContain('系初审')
  })

  it('AC-49 无建议审阅确认权限时不展示评审操作', async () => {
    const wrapper = await mountView([])
    expect(wrapper.find('[data-testid="review-actions"]').exists()).toBe(false)
  })

  it('AC-50 调整影响评估：展示课程/资源与对齐度，无数据来源项显式“无数据”，查看汇总跳转报告页', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="impact-course-count"]').text()).toContain('12')
    expect(wrapper.get('[data-testid="impact-resource-count"]').text()).toContain('3')
    expect(wrapper.get('[data-testid="impact-student-count"]').text()).toContain('无数据')
    expect(wrapper.get('[data-testid="impact-teacher-count"]').text()).toContain('无数据')
    expect(wrapper.get('[data-testid="impact-skill-alignment"]').text()).toContain('66.7%')

    await wrapper.get('[data-testid="impact-summary"]').trigger('click')
    expect(pushMock).toHaveBeenCalledWith('/reports')
  })
})
