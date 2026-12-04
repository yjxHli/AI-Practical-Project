import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  abandonImportTask,
  automatchMapping,
  confirmMapping,
  fetchImportSpec,
  fetchMapping,
  startValidation,
  type MappingView
} from '../../api/imports'
import MappingPanel from './MappingPanel.vue'

/**
 * T100：字段映射界面测试（置信度/来源/待确认提示、企业行业确认、自动匹配、保存映射、开始数据校验与放弃）。
 * 依据：spec.md#REQ-04/05、AC-05、AC-77、AC-78（v2.50.0）；plan.md#3.2 mapping/validate 接口。
 */

vi.mock('../../api/imports', () => ({
  fetchMapping: vi.fn(),
  automatchMapping: vi.fn(),
  confirmMapping: vi.fn(),
  startValidation: vi.fn(),
  abandonImportTask: vi.fn(),
  fetchImportSpec: vi.fn()
}))

const fetchMappingMock = vi.mocked(fetchMapping)
const automatchMappingMock = vi.mocked(automatchMapping)
const confirmMappingMock = vi.mocked(confirmMapping)
const startValidationMock = vi.mocked(startValidation)
const abandonImportTaskMock = vi.mocked(abandonImportTask)
const fetchImportSpecMock = vi.mocked(fetchImportSpec)

const SPEC = {
  supportedFormats: ['Excel（.xlsx）', 'CSV（UTF-8）', 'JSON'],
  formatNote: 'CSV 必须使用 UTF-8 编码',
  requiredFields: ['公司名称', '岗位名称', '工作城市', '行业分类', '技能要求', '发布日期'],
  fieldDictionary: [
    { field: 'companyName', label: '公司名称' },
    { field: 'jobName', label: '岗位名称' },
    { field: 'workLocation', label: '工作城市' },
    { field: 'industry', label: '行业分类' },
    { field: 'skillRequirement', label: '技能要求' },
    { field: 'publishDate', label: '发布日期' }
  ],
  industryRule: '行业说明',
  skillRule: '技能说明',
  compliance: '合规提醒'
}

const VIEW: MappingView = {
  taskCode: 'IMP-20261127-001',
  fileName: 'jobs.xlsx',
  fileSizeBytes: 2048,
  totalRecords: 2,
  headers: ['公司', '职位', '城市', '发布日期'],
  firstRow: ['A公司', 'Java开发工程师', '南京', '2026-11-01'],
  rules: [
    {
      sourceCol: '公司',
      targetField: 'companyName',
      confidence: 99,
      source: 'CACHE',
      suggestion: null,
      needConfirm: false
    },
    {
      sourceCol: '职位',
      targetField: 'jobName',
      confidence: 89,
      source: 'AI',
      suggestion: '建议映射为岗位名称',
      needConfirm: false
    },
    {
      sourceCol: '城市',
      targetField: 'workLocation',
      confidence: 55,
      source: 'AI',
      suggestion: '建议映射为工作地点',
      needConfirm: true
    }
  ],
  companyIndustries: []
}

async function mountPanel(view: MappingView = VIEW) {
  fetchMappingMock.mockResolvedValue(view)
  fetchImportSpecMock.mockResolvedValue(SPEC)
  const wrapper = mount(MappingPanel, { props: { taskId: 1 } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('MappingPanel', () => {
  it('AC-78 展示任务编码/表头/首行/置信度与来源，待确认字段显式提示并给出 AI 建议文案', async () => {
    const wrapper = await mountPanel()

    expect(fetchMappingMock).toHaveBeenCalledWith(1)
    const text = wrapper.text()
    expect(text).toContain('IMP-20261127-001')
    expect(text).toContain('公司')
    expect(text).toContain('A公司')
    expect(text).toContain('Java开发工程师')
    expect(text).toContain('89%')
    expect(text).toContain('自动匹配')
    expect(text).toContain('AI')
    expect(wrapper.get('[data-testid="mapping-confirm-城市"]').text()).toContain('待确认')
    expect(wrapper.get('[data-testid="mapping-suggestion-城市"]').text()).toContain('建议映射为工作地点')
  })

  it('AC-05 待确认企业行业：展示确认区，未填写行业时保存被拒绝且不提交', async () => {
    const view: MappingView = {
      ...VIEW,
      companyIndustries: [{ companyName: 'A公司', matchedIndustry: null, needConfirm: true }]
    }
    const wrapper = await mountPanel(view)

    expect(wrapper.get('[data-testid="industry-section"]').text()).toContain('A公司')

    await wrapper.get('[data-testid="save-mapping"]').trigger('click')
    await flushPromises()

    expect(confirmMappingMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="mapping-error"]').text()).toContain('请先确认')

    await wrapper.get('[data-testid="industry-input-A公司"]').setValue('互联网')
    await wrapper.get('[data-testid="save-mapping"]').trigger('click')
    await flushPromises()

    expect(confirmMappingMock).toHaveBeenCalledWith(1, {
      rules: [
        { sourceCol: '公司', targetField: 'companyName', confirmed: true },
        { sourceCol: '职位', targetField: 'jobName', confirmed: true },
        { sourceCol: '城市', targetField: 'workLocation', confirmed: true }
      ],
      companyIndustries: [{ companyName: 'A公司', industry: '互联网', confirmed: true }]
    })
    expect(startValidationMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="mapping-feedback"]').text()).toContain('字段映射已保存')
  })

  it('AC-05 文件已提供行业时不展示企业行业确认区，保存映射不触发校验入库', async () => {
    confirmMappingMock.mockResolvedValue({
      id: 1,
      taskCode: 'IMP-20261127-001',
      fileName: 'jobs.xlsx',
      fileSizeBytes: 25,
      totalRecords: 2,
      status: 'PENDING',
      companyIndustries: []
    })
    const wrapper = await mountPanel()

    expect(wrapper.find('[data-testid="industry-section"]').exists()).toBe(false)

    await wrapper.get('[data-testid="save-mapping"]').trigger('click')
    await flushPromises()

    expect(confirmMappingMock).toHaveBeenCalledWith(1, {
      rules: [
        { sourceCol: '公司', targetField: 'companyName', confirmed: true },
        { sourceCol: '职位', targetField: 'jobName', confirmed: true },
        { sourceCol: '城市', targetField: 'workLocation', confirmed: true }
      ],
      companyIndustries: []
    })
    expect(startValidationMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="mapping-feedback"]').text()).toContain('字段映射已保存')
  })

  it('AC-05 开始数据校验：先保存映射再显式触发校验入库并抛出任务', async () => {
    const task = {
      id: 1,
      taskCode: 'IMP-20261127-001',
      fileName: 'jobs.xlsx',
      fileSizeBytes: 25,
      totalRecords: 2,
      status: 'PENDING',
      companyIndustries: []
    }
    confirmMappingMock.mockResolvedValue(task)
    startValidationMock.mockResolvedValue({
      totalRecords: 2,
      validRecords: 2,
      duplicateRecords: 0,
      missingFieldRecords: 0,
      discardedRecords: 0
    })
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="start-validation"]').trigger('click')
    await flushPromises()

    expect(confirmMappingMock).toHaveBeenCalledTimes(1)
    expect(startValidationMock).toHaveBeenCalledWith(1)
    expect(wrapper.emitted('confirmed')?.[0]?.[0]).toEqual(task)
    expect(wrapper.get('[data-testid="mapping-feedback"]').text()).toContain('数据校验已完成')
  })

  it('AC-77 自动匹配剩余字段：调用 automatch 并用返回视图刷新映射', async () => {
    const automatched: MappingView = {
      ...VIEW,
      rules: VIEW.rules.map((rule) =>
        rule.sourceCol === '城市'
          ? { ...rule, targetField: 'workLocation', confidence: 95, source: 'AI', needConfirm: false }
          : rule
      )
    }
    automatchMappingMock.mockResolvedValue(automatched)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="automatch"]').trigger('click')
    await flushPromises()

    expect(automatchMappingMock).toHaveBeenCalledWith(1)
    expect(wrapper.find('[data-testid="mapping-confirm-城市"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="mapping-feedback"]').text()).toContain('自动匹配')
  })

  it('AC-78 文件信息条与匹配进度：展示文件/记录数、匹配方式、示例值与映射状态', async () => {
    const wrapper = await mountPanel()

    expect(wrapper.get('[data-testid="mapping-file-name"]').text()).toBe('jobs.xlsx')
    expect(wrapper.get('[data-testid="mapping-file-meta"]').text()).toContain('2 KB')
    expect(wrapper.get('[data-testid="mapping-file-meta"]').text()).toContain('2 条记录')
    expect(wrapper.get('[data-testid="mapping-progress"]').text()).toBe('自动匹配 3 / 3')
    expect(wrapper.get('[data-testid="mapping-method-公司"]').text()).toBe('自动匹配')
    expect(wrapper.get('[data-testid="mapping-method-职位"]').text()).toBe('AI 语义匹配')
    expect(wrapper.get('[data-testid="mapping-sample-公司"]').text()).toBe('A公司')
    expect(wrapper.get('[data-testid="mapping-status-公司"]').text()).toBe('已映射')
    expect(wrapper.get('[data-testid="mapping-pending-warning"]').text()).toContain('1 个字段')
  })

  it('AC-78 未映射字段显示待映射并计入自动匹配进度', async () => {
    const view: MappingView = {
      ...VIEW,
      rules: [
        ...VIEW.rules,
        {
          sourceCol: '公司规模',
          targetField: null,
          confidence: null,
          source: 'MANUAL',
          suggestion: null,
          needConfirm: true
        }
      ]
    }
    const wrapper = await mountPanel(view)

    expect(wrapper.get('[data-testid="mapping-progress"]').text()).toBe('自动匹配 3 / 4')
    expect(wrapper.get('[data-testid="mapping-status-公司规模"]').text()).toBe('待确认')
    expect(wrapper.get('[data-testid="mapping-sample-公司规模"]').text()).toBe('—')
    expect(wrapper.get('[data-testid="mapping-pending-warning"]').text()).toContain('2 个字段')
  })

  it('AC-05 放弃匹配：显式终止提示，确认后终止导入且不产生部分入库', async () => {
    abandonImportTaskMock.mockResolvedValue(null)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="abandon-mapping"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="abandon-confirm"]').text()).toContain('不产生任何入库数据')

    await wrapper.get('[data-testid="confirm-abandon"]').trigger('click')
    await flushPromises()

    expect(abandonImportTaskMock).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="mapping-feedback"]').text()).toContain('本次导入终止')
    expect(wrapper.emitted('abandoned')).toBeTruthy()
  })
})
