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
  type AdjustmentImpact,
  type AdjustmentWindow,
  type SuggestionItem,
  type SuggestionList
} from '../api/suggestions'
import { fetchCourseSystems } from '../api/courses'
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
  fetchAdjustmentImpact: vi.fn()
}))

vi.mock('../api/courses', () => ({
  fetchCourseSystems: vi.fn()
}))

const preCheckMock = vi.mocked(preCheckSuggestion)
const generateMock = vi.mocked(generateSuggestions)
const progressMock = vi.mocked(fetchSuggestionTask)
const listMock = vi.mocked(fetchSuggestions)
const adoptMock = vi.mocked(adoptSuggestion)
const evidenceMock = vi.mocked(fetchSuggestionEvidence)
const windowMock = vi.mocked(fetchAdjustmentWindow)
const impactMock = vi.mocked(fetchAdjustmentImpact)
const systemsMock = vi.mocked(fetchCourseSystems)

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
    { reviewLevel: '系初审', reviewStatus: '已通过', reviewTime: '2026-11-05', owner: '软件系', pendingCount: 0 },
    {
      reviewLevel: '课程委员会',
      reviewStatus: '评审中',
      reviewTime: null,
      owner: '教务处',
      pendingCount: 2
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
