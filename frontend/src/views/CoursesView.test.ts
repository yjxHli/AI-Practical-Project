import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  createCourse,
  createCourseUpdateTask,
  createSkillPoint,
  createSuggestionFromPrompt,
  downloadCourseAttachment,
  exportCourseSyllabus,
  exportSystemSyllabus,
  fetchCourseAttachments,
  fetchCourseOverview,
  fetchCourseSystems,
  fetchCourses,
  fetchCourseUpdateTasks,
  fetchSkillPoints,
  fetchTagOptions,
  fetchUpdatePrompts,
  rebuildUpdatePrompts,
  syncIndustryTags,
  uploadCourseAttachment,
  type CourseAttachmentVO,
  type CourseOverviewVO,
  type CourseSystemVO,
  type CourseUpdateTaskVO,
  type CourseVO,
  type SkillPointVO,
  type TagSyncOptionVO,
  type UpdatePromptVO
} from '../api/courses'
import CoursesView from './CoursesView.vue'

/**
 * T202/T319：前端课程维护页测试（AC-21/22/23/52/54）。
 * 体系切换（学年+版本）、课程目录分组与表单校验、大纲教学单元、技能点标签关联、
 * 概览指标与知识图谱覆盖率、更新提示与待更新/高优先级标记；
 * 大纲预览与 PDF/Excel 导出、更新提示生成专业调整建议。
 * Implements: spec.md#REQ-16~18、REQ-52~54；plan.md#3.1 /courses、#3.3 前后端联动。
 */

vi.mock('../api/courses', () => ({
  fetchCourseSystems: vi.fn(),
  createCourseSystem: vi.fn(),
  updateCourseSystem: vi.fn(),
  fetchCourses: vi.fn(),
  createCourse: vi.fn(),
  updateCourse: vi.fn(),
  fetchSkillPoints: vi.fn(),
  createSkillPoint: vi.fn(),
  updateSkillPoint: vi.fn(),
  fetchCourseOverview: vi.fn(),
  fetchUpdatePrompts: vi.fn(),
  fetchTagOptions: vi.fn(),
  syncIndustryTags: vi.fn(),
  rebuildUpdatePrompts: vi.fn(),
  exportCourseSyllabus: vi.fn(),
  exportSystemSyllabus: vi.fn(),
  createSuggestionFromPrompt: vi.fn(),
  fetchCourseUpdateTasks: vi.fn(),
  createCourseUpdateTask: vi.fn(),
  fetchCourseAttachments: vi.fn(),
  uploadCourseAttachment: vi.fn(),
  downloadCourseAttachment: vi.fn()
}))

const SYSTEMS: CourseSystemVO[] = [
  { id: 1, majorName: '软件工程', academicYear: '2025-2026', versionNo: 'V1', remark: null },
  { id: 2, majorName: '软件工程', academicYear: '2025-2026', versionNo: 'V2', remark: null }
]

const OVERVIEW: CourseOverviewVO = {
  courseSystemId: 1,
  majorName: '软件工程',
  academicYear: '2025-2026',
  versionNo: 'V1',
  remark: null,
  coverageDirection: null,
  lastUpdated: null,
  courseTotal: 2,
  coursesByCatalog: [
    { catalog: 'CORE', label: '专业核心课', count: 1 },
    { catalog: 'DIRECTION', label: '专业方向课', count: 0 },
    { catalog: 'PRACTICE', label: '实践课程', count: 1 }
  ],
  skillPointTotal: 3,
  newSkillPointsInVersion: null,
  pendingUpdateSkillPointCount: 2,
  highPriorityPendingCount: 1,
  knowledgeGraphCoveragePercent: null,
  coveredIndustryTagCount: 0,
  industryTagTotal: 0
}

const COURSES: CourseVO[] = [
  {
    id: 11,
    courseSystemId: 1,
    courseName: '数据结构',
    courseCode: 'CS101',
    catalog: 'CORE',
    catalogLabel: '专业核心课',
    semester: '2025秋',
    credits: 4,
    hours: 64,
    owner: null,
    positioningGoal: null,
    syllabus: [{ unitName: '线性表', content: '顺序表与链表', hours: 8 }]
  },
  {
    id: 12,
    courseSystemId: 1,
    courseName: '软件工程实践',
    courseCode: 'CS201',
    catalog: 'PRACTICE',
    catalogLabel: '实践课程',
    semester: '2026春',
    credits: 2,
    hours: 32,
    owner: null,
    positioningGoal: null,
    syllabus: []
  }
]

const SKILL_POINTS: SkillPointVO[] = [
  {
    id: 21,
    courseId: 11,
    skillPointCode: 'SP01',
    moduleName: '模块一',
    pointName: '掌握链表',
    abilityGoal: null,
    bloomLevel: 'APPLY',
    bloomLabel: '应用',
    tagSyncIds: [31],
    tags: [{ id: 31, tagName: 'Java', tagType: '技能' }]
  }
]

const PROMPTS: UpdatePromptVO[] = [
  {
    stdTagRef: 'Java',
    skillName: 'Java',
    growthRate: 100.0,
    courseCoverage: '课程补强',
    suggestionText: '课程已覆盖但岗位需求上升，建议补强课程内容',
    pendingUpdate: true,
    highPriority: true
  },
  {
    stdTagRef: 'Rust',
    skillName: 'Rust',
    growthRate: null,
    courseCoverage: '维持现状',
    suggestionText: '上期无岗位数据导致增长率不可计算，建议持续观察',
    pendingUpdate: false,
    highPriority: false
  }
]

const TAGS: TagSyncOptionVO[] = [
  { id: 31, sourceTagRef: 'Java', tagName: 'Java', tagType: '技能' },
  { id: 32, sourceTagRef: 'Spring', tagName: 'Spring', tagType: '工具' }
]

const fetchCourseSystemsMock = vi.mocked(fetchCourseSystems)
const fetchCourseOverviewMock = vi.mocked(fetchCourseOverview)
const fetchCoursesMock = vi.mocked(fetchCourses)
const fetchSkillPointsMock = vi.mocked(fetchSkillPoints)
const fetchUpdatePromptsMock = vi.mocked(fetchUpdatePrompts)
const fetchTagOptionsMock = vi.mocked(fetchTagOptions)
const createCourseMock = vi.mocked(createCourse)
const createSkillPointMock = vi.mocked(createSkillPoint)
const syncIndustryTagsMock = vi.mocked(syncIndustryTags)
const rebuildUpdatePromptsMock = vi.mocked(rebuildUpdatePrompts)
const exportCourseSyllabusMock = vi.mocked(exportCourseSyllabus)
const exportSystemSyllabusMock = vi.mocked(exportSystemSyllabus)
const createSuggestionFromPromptMock = vi.mocked(createSuggestionFromPrompt)
const fetchCourseUpdateTasksMock = vi.mocked(fetchCourseUpdateTasks)
const createCourseUpdateTaskMock = vi.mocked(createCourseUpdateTask)
const fetchAttachmentsMock = vi.mocked(fetchCourseAttachments)
const uploadAttachmentMock = vi.mocked(uploadCourseAttachment)
const downloadAttachmentMock = vi.mocked(downloadCourseAttachment)

const UPDATE_TASKS: CourseUpdateTaskVO[] = [
  {
    id: 1,
    courseId: 11,
    updateType: '课程内容更新',
    dueDate: '2026-12-31',
    description: '补充 RAG 实验',
    status: 'PENDING',
    createdAt: '2026-12-01T10:00:00'
  }
]

async function mountView(attachments: CourseAttachmentVO[] = []) {
  fetchCourseSystemsMock.mockResolvedValue({ records: SYSTEMS, total: 2 })
  fetchCourseOverviewMock.mockResolvedValue(OVERVIEW)
  fetchCoursesMock.mockResolvedValue({ records: COURSES, total: 2 })
  fetchSkillPointsMock.mockResolvedValue(SKILL_POINTS)
  fetchUpdatePromptsMock.mockResolvedValue(PROMPTS)
  fetchTagOptionsMock.mockResolvedValue(TAGS)
  fetchCourseUpdateTasksMock.mockResolvedValue(UPDATE_TASKS)
  createCourseUpdateTaskMock.mockResolvedValue(UPDATE_TASKS[0])
  fetchAttachmentsMock.mockResolvedValue(attachments)
  createCourseMock.mockImplementation(async (_systemId, command) => ({
    ...COURSES[0],
    ...command,
    id: 13,
    catalogLabel: '专业核心课'
  }))
  createSkillPointMock.mockResolvedValue(SKILL_POINTS[0])
  syncIndustryTagsMock.mockResolvedValue({ synced: 2, total: 2 })
  rebuildUpdatePromptsMock.mockResolvedValue(undefined)
  exportCourseSyllabusMock.mockResolvedValue(new Blob(['pdf']))
  exportSystemSyllabusMock.mockResolvedValue(new Blob(['excel']))
  createSuggestionFromPromptMock.mockResolvedValue({
    id: 88,
    adjNo: 'ADJ-20261201-001',
    type: '课程内容',
    priority: '高',
    description: '课程内容更新（Java）',
    status: '待确认'
  })

  const pinia = createPinia()
  setActivePinia(pinia)
  const wrapper = mount(CoursesView, { global: { plugins: [pinia] } })
  await flushPromises()
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
  Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:mock'), configurable: true })
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true })
})

describe('CoursesView', () => {
  it('AC-21 体系切换：当前 UI 通过体系下拉切换，概览与课程按新体系加载', async () => {
    const wrapper = await mountView()

    expect(fetchCourseSystemsMock).toHaveBeenCalledWith({
      academicYear: undefined,
      versionNo: undefined,
      page: 1,
      pageSize: 50
    })

    await wrapper.get('[data-testid="courses-system-select"]').setValue('2')
    await flushPromises()
    expect(fetchCourseOverviewMock).toHaveBeenLastCalledWith(2)
    expect(fetchCoursesMock).toHaveBeenLastCalledWith(2, expect.any(Object))
  })

  it('AC-22 课程目录分组展示；必填校验拦截；大纲教学单元随保存提交', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="courses-group-CORE"]').text()).toContain('数据结构')
    expect(wrapper.get('[data-testid="courses-group-PRACTICE"]').text()).toContain('软件工程实践')
    expect(wrapper.get('[data-testid="courses-group-DIRECTION"]').text()).toContain('暂无课程')

    await wrapper.get('[data-testid="course-submit"]').trigger('submit')
    await flushPromises()
    expect(wrapper.get('[data-testid="course-form-error"]').text()).toContain('不能为空')
    expect(createCourseMock).not.toHaveBeenCalled()

    await wrapper.get('[data-testid="course-name"]').setValue('操作系统')
    await wrapper.get('[data-testid="course-code"]').setValue('CS301')
    await wrapper.get('[data-testid="syllabus-add-unit"]').trigger('click')
    await wrapper.get('[data-testid="syllabus-unit-name-0"]').setValue('进程管理')
    await wrapper.get('[data-testid="syllabus-unit-hours-0"]').setValue('8')
    await wrapper.get('[data-testid="course-submit"]').trigger('submit')
    await flushPromises()

    expect(createCourseMock).toHaveBeenCalledWith(1, expect.objectContaining({
      courseName: '操作系统',
      courseCode: 'CS301',
      catalog: 'CORE',
      syllabus: [expect.objectContaining({ unitName: '进程管理', hours: 8 })]
    }))
  })

  it('AC-23 选择课程后维护技能点并关联多个技能标签', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="course-item-11"]').trigger('click')
    await flushPromises()
    expect(fetchSkillPointsMock).toHaveBeenCalledWith(11)
    expect(wrapper.get('[data-testid="skill-point-list"]').text()).toContain('SP01')
    expect(wrapper.get('[data-testid="skill-point-tag-21-31"]').text()).toContain('Java')

    await wrapper.get('[data-testid="skill-point-code"]').setValue('SP02')
    await wrapper.get('[data-testid="skill-point-name"]').setValue('掌握二叉树')
    await wrapper.get('[data-testid="skill-point-bloom"]').setValue('APPLY')
    await wrapper.get('[data-testid="tag-option-31"]').setValue(true)
    await wrapper.get('[data-testid="tag-option-32"]').setValue(true)
    await wrapper.get('[data-testid="skill-point-submit"]').trigger('submit')
    await flushPromises()

    expect(createSkillPointMock).toHaveBeenCalledWith(11, expect.objectContaining({
      skillPointCode: 'SP02',
      pointName: '掌握二叉树',
      bloomLevel: 'APPLY',
      tagSyncIds: [31, 32]
    }))
  })

  it('AC-52 概览展示课程总数/知识技能点/待更新技能点及细分（高优先级/覆盖率）', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="overview-course-total"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="overview-skill-points"]').text()).toBe('3')
    expect(wrapper.get('[data-testid="overview-pending"]').text()).toBe('2')
    expect(wrapper.get('[data-testid="overview-high"]').text()).toContain('1')
    expect(wrapper.get('[data-testid="overview-coverage"]').text()).toContain('无法计算')
  })

  it('AC-54 更新提示：逐条展示增长率/覆盖情况/建议，并标记待更新与高优先级', async () => {
    const wrapper = await mountView()

    const first = wrapper.get('[data-testid="prompt-item-0"]')
    expect(first.text()).toContain('Java')
    expect(first.text()).toContain('100.0%')
    expect(first.text()).toContain('课程补强')
    expect(first.text()).toContain('建议补强课程内容')
    expect(first.find('[data-testid="prompt-pending"]').exists()).toBe(true)
    expect(first.find('[data-testid="prompt-high"]').exists()).toBe(true)

    const second = wrapper.get('[data-testid="prompt-item-1"]')
    expect(second.text()).toContain('无法计算')
    expect(second.text()).toContain('维持现状')
    expect(second.find('[data-testid="prompt-pending"]').exists()).toBe(false)
    expect(second.find('[data-testid="prompt-high"]').exists()).toBe(false)
  })

  it('AC-53 同步产业技能标签后刷新候选标签与更新提示', async () => {
    const wrapper = await mountView()
    const before = fetchTagOptionsMock.mock.calls.length

    await wrapper.get('[data-testid="courses-sync-tags"]').trigger('click')
    await flushPromises()

    expect(syncIndustryTagsMock).toHaveBeenCalled()
    expect(fetchTagOptionsMock.mock.calls.length).toBeGreaterThan(before)
    expect(fetchUpdatePromptsMock.mock.calls.length).toBeGreaterThan(1)
  })

  it('AC-53/AC-54 可见“重建更新提示”入口：调用 rebuild 接口并刷新提示列表', async () => {
    const wrapper = await mountView()
    const before = fetchUpdatePromptsMock.mock.calls.length

    await wrapper.get('[data-testid="courses-rebuild-prompts"]').trigger('click')
    await flushPromises()

    expect(rebuildUpdatePromptsMock).toHaveBeenCalled()
    expect(fetchUpdatePromptsMock.mock.calls.length).toBeGreaterThan(before)
  })

  it('AC-53 重建更新提示失败时显式提示，不静默忽略', async () => {
    const wrapper = await mountView()
    rebuildUpdatePromptsMock.mockRejectedValueOnce(new Error('rebuild failed'))

    await wrapper.get('[data-testid="courses-rebuild-prompts"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="courses-error"]').text()).toContain('系统繁忙')
  })

  it('AC-22 选中课程展示课程单元与课时结构，与技能变化提示并排', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="course-item-11"]').trigger('click')
    await flushPromises()

    const subtitle = wrapper.get('[data-testid="course-unit-subtitle"]')
    expect(subtitle.text()).toContain('数据结构')
    expect(wrapper.find('[data-testid="update-prompts"]').exists()).toBe(true)
  })

  it('REQ-17 新增课程后自动选中该课程，可继续维护其知识技能点', async () => {
    const wrapper = await mountView()

    const modal = () => wrapper.get('[data-testid="course-modal"]').element as HTMLElement
    expect(modal().style.display).toBe('none')
    await wrapper.get('[data-testid="course-create-toggle"]').trigger('click')
    await flushPromises()
    expect(modal().style.display).not.toBe('none')

    await wrapper.get('[data-testid="course-name"]').setValue('操作系统')
    await wrapper.get('[data-testid="course-code"]').setValue('CS301')
    await wrapper.get('[data-testid="course-submit"]').trigger('submit')
    await flushPromises()

    expect(createCourseMock).toHaveBeenCalled()
    expect(fetchSkillPointsMock).toHaveBeenCalledWith(13)
    expect(modal().style.display).toBe('none')
  })

  it('AC-23 知识点表格展示关联技能标签名称', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="course-item-11"]').trigger('click')
    await flushPromises()

    const detail = wrapper.get('[data-testid="course-detail"]')
    expect(detail.text()).toContain('掌握链表')
    expect(detail.text()).toContain('模块一')
    expect(detail.get('[data-testid="course-skill-point-count"]').text()).toBe('1')
    expect(detail.get('[data-testid="course-tag-count"]').text()).toBe('1')
    expect(detail.text()).toContain('Java')
  })

  it('REQ-17 课程体系整体系大纲导出触发对应格式请求', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="system-syllabus-export-pdf"]').trigger('click')
    await flushPromises()
    expect(exportSystemSyllabusMock).toHaveBeenCalledWith(1, 'PDF')

    await wrapper.get('[data-testid="system-syllabus-export-excel"]').trigger('click')
    await flushPromises()
    expect(exportSystemSyllabusMock).toHaveBeenLastCalledWith(1, 'EXCEL')
  })

  it('AC-22 发起课程更新任务并展示在任务列表', async () => {
    const wrapper = await mountView()
    await wrapper.get('[data-testid="course-item-11"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="update-task-list"]').text()).toContain('补充 RAG 实验')
    await wrapper.get('[data-testid="course-update-open"]').trigger('click')
    await wrapper.get('[data-testid="update-task-desc"]').setValue('更新实践案例')
    await wrapper.get('[data-testid="update-task-submit"]').trigger('submit')
    await flushPromises()

    expect(createCourseUpdateTaskMock).toHaveBeenCalledWith(11, expect.objectContaining({
      updateType: '课程内容更新',
      description: '更新实践案例'
    }))
    expect(fetchCourseUpdateTasksMock).toHaveBeenCalledWith(11)
  })

  it('AC-54 更新提示生成课程内容建议并回显建议编号', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="prompt-to-suggestion-0"]').trigger('click')
    await flushPromises()

    expect(createSuggestionFromPromptMock).toHaveBeenCalledWith('Java')
    expect(wrapper.get('[data-testid="prompt-item-0"]').text()).toContain('ADJ-20261201-001')
  })

  it('AC-32 课程附件：展示附件列表并触发下载', async () => {
    const wrapper = await mountView([
      {
        id: 5,
        courseId: 11,
        originalName: '课程大纲.pdf',
        fileSize: 2048,
        uploadedAt: '2026-12-04T10:00:00'
      }
    ])
    await flushPromises()

    expect(fetchAttachmentsMock).toHaveBeenCalledWith(11)
    expect(wrapper.get('[data-testid="course-attachment-row-5"]').text()).toContain('课程大纲.pdf')

    downloadAttachmentMock.mockResolvedValue(new Blob(['pdf']))
    await wrapper.get('[data-testid="course-attachment-download-5"]').trigger('click')
    await flushPromises()
    expect(downloadAttachmentMock).toHaveBeenCalledWith(11, 5)
  })

  it('AC-32 上传课程附件后刷新列表', async () => {
    const wrapper = await mountView()
    const input = wrapper.get('[data-testid="course-attachment-input"]')
    const file = new File(['content'], '教学单元.docx', {
      type: 'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
    })
    Object.defineProperty(input.element, 'files', { value: [file], configurable: true })
    uploadAttachmentMock.mockResolvedValue({
      id: 6,
      courseId: 11,
      originalName: '教学单元.docx',
      fileSize: 7,
      uploadedAt: '2026-12-04T11:00:00'
    })

    await input.trigger('change')
    await flushPromises()

    expect(uploadAttachmentMock).toHaveBeenCalledWith(11, file)
    expect(fetchAttachmentsMock).toHaveBeenCalledTimes(2)
  })
})
