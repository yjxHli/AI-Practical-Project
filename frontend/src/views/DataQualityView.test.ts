import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  correctJobFamily,
  deleteDataRecord,
  fetchCleanRules,
  fetchQualityIssues,
  fetchQualityLedger,
  fetchQualityOverview,
  fetchRecordTraceability,
  updateDataRecord,
  updateDuplicateFlag
} from '../api/dataQuality'
import { ApiError } from '../types/api'
import DataQualityView from './DataQualityView.vue'

/**
 * T147：数据质量管理页测试（按记录 ID 定位后维护）。
 * 依据：spec.md#REQ-57、AC-59、REQ-11、AC-13、INV-04；plan.md#3.2 /api/v1/data/records/**、#3.1 /data-quality。
 */

vi.mock('../api/dataQuality', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../api/dataQuality')>()
  return {
    ...actual,
    fetchRecordTraceability: vi.fn(),
    updateDataRecord: vi.fn(),
    deleteDataRecord: vi.fn(),
    updateDuplicateFlag: vi.fn(),
    correctJobFamily: vi.fn(),
    fetchQualityOverview: vi.fn(),
    fetchQualityIssues: vi.fn(),
    fetchCleanRules: vi.fn(),
    updateCleanRule: vi.fn(),
    fetchQualityLedger: vi.fn()
  }
})

const traceMock = vi.mocked(fetchRecordTraceability)
const updateMock = vi.mocked(updateDataRecord)
const deleteMock = vi.mocked(deleteDataRecord)
const duplicateMock = vi.mocked(updateDuplicateFlag)
const familyMock = vi.mocked(correctJobFamily)
const overviewMock = vi.mocked(fetchQualityOverview)
const issuesMock = vi.mocked(fetchQualityIssues)
const rulesMock = vi.mocked(fetchCleanRules)
const ledgerMock = vi.mocked(fetchQualityLedger)

const TRACE = {
  recordId: 9,
  sourceChannel: '人工导入',
  collectedAt: '2026-11-20 10:00:00',
  sourceUrl: '未提供'
}

async function mountView() {
  traceMock.mockResolvedValue(TRACE)
  overviewMock.mockResolvedValue({
    pendingCount: 18, duplicateCount: 7, missingCount: 6, unmatchedCount: 5,
    ruleTotal: 12, ruleEnabled: 9, ruleDisabled: 3,
    weeklyHandledCount: 46, traceRatePercent: 100
  })
  issuesMock.mockResolvedValue([
    {
      id: 9, jobName: '大模型应用开发工程师', companyName: '苏州智算科技',
      sourceChannel: '智联招聘', publishDate: '2026-09-12', issueType: 'DUPLICATE'
    }
  ])
  rulesMock.mockResolvedValue([
    {
      ruleCode: 'DEDUP_FINGERPRINT', ruleName: '按职位指纹去重', enabled: true,
      params: null, updatedBy: null, updatedAt: null
    }
  ])
  ledgerMock.mockResolvedValue({ records: [] })
  const wrapper = mount(DataQualityView)
  await flushPromises()
  return wrapper
}

async function locate(wrapper: Awaited<ReturnType<typeof mountView>>) {
  await wrapper.get('[data-testid="dq-record-id"]').setValue('9')
  await wrapper.get('[data-testid="dq-locate"]').trigger('click')
  await flushPromises()
}

async function fillEditForm(wrapper: Awaited<ReturnType<typeof mountView>>) {
  await wrapper.get('[data-testid="dq-form-company"]').setValue('南京云创')
  await wrapper.get('[data-testid="dq-form-job"]').setValue('Java 开发工程师')
  await wrapper.get('[data-testid="dq-form-city"]').setValue('南京')
  await wrapper.get('[data-testid="dq-form-date"]').setValue('2026-11-20')
  await wrapper.get('[data-testid="dq-form-industry"]').setValue('软件')
  await wrapper.get('[data-testid="dq-form-salary"]').setValue('20-30K')
  await wrapper.get('[data-testid="dq-form-jobtext"]').setValue('负责后端开发')
  await wrapper.get('[data-testid="dq-form-education"]').setValue('本科')
  await wrapper.get('[data-testid="dq-form-experience"]').setValue('3-5 年')
}

describe('DataQualityView 数据质量管理', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-59 概览与问题清单展示待处理/重复/清洗规则/本周处置', async () => {
    const wrapper = await mountView()

    expect(wrapper.get('[data-testid="quality-pending"]').text()).toBe('18')
    expect(wrapper.get('[data-testid="quality-breakdown"]').text()).toContain('重复 7 · 缺失 6 · 未匹配 5')
    expect(wrapper.get('[data-testid="quality-duplicate"]').text()).toBe('7')
    expect(wrapper.get('[data-testid="quality-rules"]').text()).toBe('12')
    expect(wrapper.findAll('[data-testid="quality-issue-row"]')).toHaveLength(1)
    expect(wrapper.get('[data-testid="quality-issue-list"]').text()).toContain('大模型应用开发工程师')
  })

  it('AC-59 按记录 ID 定位并展示溯源信息（缺失字段显示“未提供”）', async () => {
    const wrapper = await mountView()

    await locate(wrapper)

    expect(traceMock).toHaveBeenCalledWith(9)
    const trace = wrapper.get('[data-testid="dq-trace"]')
    expect(trace.text()).toContain('人工导入')
    expect(trace.text()).toContain('2026-11-20 10:00:00')
    expect(trace.text()).toContain('未提供')
  })

  it('AC-59 编辑记录：保存后提示已记入审计留痕', async () => {
    updateMock.mockResolvedValue(undefined)
    const wrapper = await mountView()
    await locate(wrapper)
    await fillEditForm(wrapper)

    await wrapper.get('[data-testid="dq-save"]').trigger('click')
    await flushPromises()

    expect(updateMock).toHaveBeenCalledWith(9, {
      companyName: '南京云创',
      jobName: 'Java 开发工程师',
      workLocation: '南京',
      publishDate: '2026-11-20',
      industry: '软件',
      salary: '20-30K',
      jobText: '负责后端开发',
      educationRequirement: '本科',
      workExperience: '3-5 年'
    })
    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('审计')
  })

  it('AC-59 删除记录：执行删除并提示审计留痕', async () => {
    deleteMock.mockResolvedValue(undefined)
    const wrapper = await mountView()
    await locate(wrapper)

    await wrapper.get('[data-testid="dq-delete"]').trigger('click')
    await flushPromises()

    expect(deleteMock).toHaveBeenCalledWith(9)
    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('审计')
  })

  it('AC-59 重复标记：可取消与重新标记，均写入审计留痕提示', async () => {
    duplicateMock.mockResolvedValue(undefined)
    const wrapper = await mountView()
    await locate(wrapper)

    await wrapper.get('[data-testid="dq-duplicate"]').setValue(true)
    await wrapper.get('[data-testid="dq-duplicate-save"]').trigger('click')
    await flushPromises()
    expect(duplicateMock).toHaveBeenLastCalledWith(9, true)
    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('审计')

    await wrapper.get('[data-testid="dq-duplicate"]').setValue(false)
    await wrapper.get('[data-testid="dq-duplicate-save"]').trigger('click')
    await flushPromises()
    expect(duplicateMock).toHaveBeenLastCalledWith(9, false)
  })

  it('AC-13 岗位族人工校正：提交固定四类岗位族并提示审计留痕', async () => {
    familyMock.mockResolvedValue(undefined)
    const wrapper = await mountView()
    await locate(wrapper)

    await wrapper.get('[data-testid="dq-job-family"]').setValue('DATA_AI')
    await wrapper.get('[data-testid="dq-job-family-save"]').trigger('click')
    await flushPromises()

    expect(familyMock).toHaveBeenCalledWith(9, 'DATA_AI')
    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('审计')
  })

  it('AC-13/INV-04 AI 协同与软数智云标记不可修改：仅展示只读说明，无修改入口', async () => {
    const wrapper = await mountView()

    const readonly = wrapper.get('[data-testid="dq-ai-readonly"]').text()
    expect(readonly).toContain('AI 协同')
    expect(readonly).toContain('软数智云')
    expect(readonly).toContain('不可人工修改')
    expect(wrapper.find('[data-testid="dq-ai-collab"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="dq-soft-digital-cloud"]').exists()).toBe(false)
  })

  it('AC-59 未定位记录时执行维护：显式提示且不发起请求', async () => {
    const wrapper = await mountView()

    await wrapper.get('[data-testid="dq-save"]').trigger('click')
    await flushPromises()

    expect(updateMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('请先输入记录 ID')
  })

  it('AC-59 维护失败：显式展示后端错误信息（不静默失败）', async () => {
    updateMock.mockRejectedValue(new ApiError('CONFLICT', '岗位记录编辑失败: 9', 409))
    const wrapper = await mountView()
    await locate(wrapper)
    await fillEditForm(wrapper)

    await wrapper.get('[data-testid="dq-save"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="dq-message"]').text()).toContain('岗位记录编辑失败')
  })
})
