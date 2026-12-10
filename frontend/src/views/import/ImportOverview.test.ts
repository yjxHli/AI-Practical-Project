import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchFieldRecognition,
  fetchImportOverview,
  fetchImportSpec,
  type FieldRecognition,
  type ImportOverview,
  type ImportSpec
} from '../../api/imports'
import ImportOverviewPanel from './ImportOverview.vue'

/**
 * T106：导入概览区与规范/字段识别入口测试。
 * 依据：spec.md#REQ-55/70/71、AC-81、AC-82、AC-83；plan.md#3.2 /imports/overview、/imports/spec、/imports/field-recognition。
 */

vi.mock('../../api/imports', () => ({
  fetchImportOverview: vi.fn(),
  fetchImportSpec: vi.fn(),
  fetchFieldRecognition: vi.fn()
}))

const fetchImportOverviewMock = vi.mocked(fetchImportOverview)
const fetchImportSpecMock = vi.mocked(fetchImportSpec)
const fetchFieldRecognitionMock = vi.mocked(fetchFieldRecognition)

const OVERVIEW: ImportOverview = {
  weekCompletedCount: 12,
  weekAnalyzingCount: 3,
  weekPendingCount: 5,
  todayProcessedRecords: 600000,
  todayValidRecords: 540000,
  analysisDurationMs: 12500,
  modelVersion: 'deepseek-v3',
  queuePriority: 'HIGH'
}

const SPEC: ImportSpec = {
  supportedFormats: ['Excel（.xlsx）', 'CSV（UTF-8）', 'JSON'],
  formatNote: 'CSV 必须使用 UTF-8 编码；JSON 支持对象数组或 { data: [] } 结构',
  requiredFields: ['公司名称', '岗位名称', '工作城市', '行业分类', '技能要求', '发布日期'],
  fieldDictionary: [
    { field: 'companyName', label: '公司名称' },
    { field: 'jobName', label: '岗位名称' }
  ],
  industryRule: '行业分类：文件提供则优先使用，缺省按企业行业匹配，仍缺省需人工确认并回写企业',
  skillRule: '技能要求：必填映射字段，导入后由 AI 归一为标准技能标签',
  compliance: '数据须来自合法公开渠道，禁止导入个人信息以外的敏感数据'
}

const RECOGNITION: FieldRecognition = {
  jobNameRecognitionRate: 100.0,
  skillExtractionRate: 60.0,
  cityStandardizationRate: 90.0,
  highRiskFields: [
    { fieldName: '技能实体抽取', recognitionRate: 60.0, advice: '识别率低于 90%，请在字段映射确认环节人工确认' }
  ]
}

async function mountPanel(overview: ImportOverview = OVERVIEW) {
  fetchImportOverviewMock.mockResolvedValue(overview)
  fetchImportSpecMock.mockResolvedValue(SPEC)
  fetchFieldRecognitionMock.mockResolvedValue(RECOGNITION)
  const wrapper = mount(ImportOverviewPanel, { props: { currentStep: 1 } })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ImportOverview', () => {
  it('AC-83 概览统计：本周任务按状态分组、今日处理与去重后有效记录、自动分析耗时含模型版本与队列优先级', async () => {
    const wrapper = await mountPanel()

    expect(wrapper.get('[data-testid="overview-completed"]').text()).toContain('12')
    expect(wrapper.get('[data-testid="overview-analyzing"]').text()).toContain('3')
    expect(wrapper.get('[data-testid="overview-pending"]').text()).toContain('5')
    expect(wrapper.get('[data-testid="overview-today-processed"]').text()).toContain('600000')
    expect(wrapper.get('[data-testid="overview-today-valid"]').text()).toContain('540000')
    expect(wrapper.get('[data-testid="overview-analysis-duration"]').text()).toContain('12.5 秒')
    expect(wrapper.get('[data-testid="overview-model-version"]').text()).toContain('deepseek-v3')
    expect(wrapper.get('[data-testid="overview-queue-priority"]').text()).toContain('HIGH')
  })

  it('AC-83 尚无分析记录：耗时/模型版本/队列优先级显式展示占位，不伪造数值', async () => {
    const wrapper = await mountPanel({
      ...OVERVIEW,
      analysisDurationMs: null,
      modelVersion: null,
      queuePriority: null
    })

    expect(wrapper.get('[data-testid="overview-analysis-duration"]').text()).toContain('—')
    expect(wrapper.get('[data-testid="overview-model-version"]').text()).toContain('—')
    expect(wrapper.get('[data-testid="overview-queue-priority"]').text()).toContain('—')
  })

  it('AC-81 导入规范：展示格式与编码、必填字段、行业分类说明、技能字段说明与合规提醒', async () => {
    const wrapper = await mountPanel()

    const text = wrapper.get('[data-testid="spec-section"]').text()
    expect(text).toContain('Excel（.xlsx）')
    expect(text).toContain('UTF-8')
    expect(text).toContain('公司名称')
    expect(text).toContain('发布日期')
    expect(text).toContain('企业行业匹配')
    expect(text).toContain('由 AI 归一为标准技能标签')
    expect(text).toContain('合法公开渠道')
  })

  it('AC-82 字段识别说明常驻展示，字段映射说明入口改为弹窗展示全部规范与字段字典', async () => {
    const wrapper = await mountPanel()

    // 识别率随页面加载即展示（真实接口），无需点击。
    expect(fetchFieldRecognitionMock).toHaveBeenCalled()
    expect(wrapper.get('[data-testid="recognition-job-name"]').text()).toContain('100')
    expect(wrapper.get('[data-testid="recognition-skill"]').text()).toContain('60')
    expect(wrapper.get('[data-testid="recognition-city"]').text()).toContain('90')
    expect(wrapper.get('[data-testid="high-risk-0"]').text()).toContain('技能实体抽取')
    expect(wrapper.get('[data-testid="high-risk-0"]').text()).toContain('人工确认')

    // 弹窗默认关闭，点击后展示全部规范与字段字典。
    const modal = () => wrapper.get('[data-testid="field-mapping-modal"]').element as HTMLElement
    expect(modal().style.display).toBe('none')
    await wrapper.get('[data-testid="show-field-recognition"]').trigger('click')
    expect(modal().style.display).not.toBe('none')
    const rules = wrapper.get('[data-testid="field-mapping-rules"]').text()
    expect(rules).toContain('文件格式与编码')
    expect(rules).toContain('数据合规')
    expect(wrapper.get('[data-testid="field-mapping-modal"]').text()).toContain('companyName')
  })

  it('T107 五步流程指示器：上传文件→字段映射→数据校验→自动分析→完成，当前步骤高亮', async () => {
    fetchImportOverviewMock.mockResolvedValue(OVERVIEW)
    fetchImportSpecMock.mockResolvedValue(SPEC)
    const wrapper = mount(ImportOverviewPanel, { props: { currentStep: 3 } })
    await flushPromises()

    expect(wrapper.get('[data-testid="flow-step-1"]').text()).toContain('上传文件')
    expect(wrapper.get('[data-testid="flow-step-2"]').text()).toContain('字段映射')
    expect(wrapper.get('[data-testid="flow-step-3"]').text()).toContain('数据校验')
    expect(wrapper.get('[data-testid="flow-step-4"]').text()).toContain('自动分析')
    expect(wrapper.get('[data-testid="flow-step-5"]').text()).toContain('完成')
    expect(wrapper.get('[data-testid="flow-step-3"]').classes()).toContain('active')
  })
})
