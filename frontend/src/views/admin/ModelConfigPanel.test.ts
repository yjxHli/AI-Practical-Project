import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  changeModelStatus,
  createModel,
  deleteModel,
  fetchModelQuota,
  fetchModels,
  fetchRoutePolicy,
  saveModelQuota,
  saveRoutePolicy,
  testModelConnection,
  type ModelItem,
  type ModelQuotaInfo,
  type RoutePolicy
} from '../../api/models'
import ModelConfigPanel from './ModelConfigPanel.vue'

/**
 * T256：前端模型配置面板测试（AC-69/70/71）。
 * 模型接入新增（Key 密文保存不可回显）/启停、路由策略主备与触发条件、配额预警与调用量统计。
 * Implements: spec.md#REQ-67~69、AC-69~71；plan.md#3.1 /admin。
 */

vi.mock('../../api/models', () => ({
  fetchModels: vi.fn(),
  createModel: vi.fn(),
  updateModel: vi.fn(),
  deleteModel: vi.fn(),
  changeModelStatus: vi.fn(),
  fetchRoutePolicy: vi.fn(),
  saveRoutePolicy: vi.fn(),
  fetchModelQuota: vi.fn(),
  saveModelQuota: vi.fn(),
  testModelConnection: vi.fn()
}))

const modelsMock = vi.mocked(fetchModels)
const createMock = vi.mocked(createModel)
const deleteMock = vi.mocked(deleteModel)
const statusMock = vi.mocked(changeModelStatus)
const policyMock = vi.mocked(fetchRoutePolicy)
const savePolicyMock = vi.mocked(saveRoutePolicy)
const quotaMock = vi.mocked(fetchModelQuota)
const saveQuotaMock = vi.mocked(saveModelQuota)
const testConnectionMock = vi.mocked(testModelConnection)

const MODELS: ModelItem[] = [
  {
    modelId: 1,
    modelName: '通义千问',
    provider: '阿里云',
    accessType: 'API',
    baseUrl: 'https://dashscope.example.com',
    status: 'GREY',
    statusLabel: '灰度验证',
    remark: null
  },
  {
    modelId: 2,
    modelName: '本地推理模型',
    provider: '本地',
    accessType: 'LOCAL',
    baseUrl: 'http://localhost:8000',
    status: 'ENABLED',
    statusLabel: '已启用',
    remark: '备用'
  }
]

const POLICY: RoutePolicy = {
  primaryModelId: 1,
  backupModelId: 2,
  consecutiveFailures: 3,
  timeoutMillis: 5000,
  errorRatePct: 50,
  enabled: true,
  activeModelId: 1
}

const QUOTA: ModelQuotaInfo = {
  modelId: 1,
  quotaMonth: '2026-11',
  monthlyTokenQuota: 100000,
  usedTokens: 60000,
  alertThresholdPct: 80,
  notifyMethod: 'IN_APP'
}

async function mountPanel(): Promise<VueWrapper> {
  modelsMock.mockResolvedValue(MODELS)
  policyMock.mockResolvedValue(POLICY)
  createMock.mockResolvedValue(MODELS[0]!)
  deleteMock.mockResolvedValue(undefined)
  statusMock.mockResolvedValue(undefined)
  savePolicyMock.mockResolvedValue(POLICY)
  quotaMock.mockResolvedValue(QUOTA)
  saveQuotaMock.mockResolvedValue({ ...QUOTA, monthlyTokenQuota: 500000, alertThresholdPct: 90 })

  const wrapper = mount(ModelConfigPanel)
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('ModelConfigPanel 模型配置', () => {
  it('AC-69 模型接入列表与新增：保存后进入灰度验证，API Key 密文保存且不再回显', async () => {
    const wrapper = await mountPanel()

    expect(wrapper.findAll('[data-testid="model-row"]')).toHaveLength(2)
    expect(wrapper.text()).toContain('灰度验证')

    await wrapper.get('[data-testid="model-name-input"]').setValue('新模型')
    await wrapper.get('[data-testid="model-provider-input"]').setValue('服务商A')
    await wrapper.get('[data-testid="model-base-url-input"]').setValue('https://api.example.com')
    await wrapper.get('[data-testid="model-api-key-input"]').setValue('sk-secret-key')
    await wrapper.get('[data-testid="model-submit"]').trigger('submit')
    await flushPromises()

    expect(createMock).toHaveBeenCalledWith({
      modelName: '新模型',
      provider: '服务商A',
      accessType: 'API',
      baseUrl: 'https://api.example.com',
      apiKey: 'sk-secret-key',
      remark: undefined
    })
    expect(modelsMock).toHaveBeenCalledTimes(2)
    const keyInput = wrapper.get('[data-testid="model-api-key-input"]').element as HTMLInputElement
    expect(keyInput.value).toBe('')
    expect(wrapper.text()).not.toContain('sk-secret-key')
    expect(wrapper.get('[data-testid="model-save-hint"]').text()).toContain('灰度验证')
  })

  it('AC-69 模型启停：灰度验证模型可直接启用，已启用模型可停用', async () => {
    const wrapper = await mountPanel()

    // GREY（灰度验证）直接显示「启用」，无需先停用再启用。
    const enableButton = wrapper.get('[data-testid="model-enable-1"]')
    expect(enableButton.text()).toBe('启用')
    await enableButton.trigger('click')
    await flushPromises()
    expect(statusMock).toHaveBeenCalledWith(1, 'ENABLE')

    await wrapper.get('[data-testid="model-disable-2"]').trigger('click')
    await flushPromises()
    expect(statusMock).toHaveBeenCalledWith(2, 'DISABLE')
  })

  it('AC-70 路由策略：展示主备/连续失败/超时/错误率并可保存', async () => {
    const wrapper = await mountPanel()

    expect((wrapper.get('[data-testid="route-primary"]').element as HTMLSelectElement).value).toBe('1')
    expect((wrapper.get('[data-testid="route-backup"]').element as HTMLSelectElement).value).toBe('2')

    await wrapper.get('[data-testid="route-failures"]').setValue('4')
    await wrapper.get('[data-testid="route-timeout"]').setValue('6000')
    await wrapper.get('[data-testid="route-error-rate"]').setValue('40')
    await wrapper.get('[data-testid="route-save"]').trigger('submit')
    await flushPromises()

    expect(savePolicyMock).toHaveBeenCalledWith({
      primaryModelId: 1,
      backupModelId: 2,
      consecutiveFailures: 4,
      timeoutMillis: 6000,
      errorRatePct: 40,
      enabled: true
    })
    expect(wrapper.get('[data-testid="route-hint"]').text()).toContain('已保存')
  })

  it('AC-71 配额预警与调用量：展示本月已用/配额与占比，并可保存阈值与通知方式', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="quota-model"]').setValue('1')
    await flushPromises()

    expect(quotaMock).toHaveBeenCalledWith(1)
    // 布局对齐原型后：用量以千分位展示，占比在卡片汇总区呈现。
    const panelText = wrapper.get('[data-testid="quota-panel"]').text()
    expect(panelText).toContain('60,000')
    expect(panelText).toContain('100,000')
    expect(panelText).toContain('60.0%')

    await wrapper.get('[data-testid="quota-threshold"]').setValue('90')
    await wrapper.get('[data-testid="quota-notify"]').setValue('IN_APP')
    await wrapper.get('[data-testid="quota-save"]').trigger('submit')
    await flushPromises()

    expect(saveQuotaMock).toHaveBeenCalledWith(1, {
      monthlyTokenQuota: 100000,
      alertThresholdPct: 90,
      notifyMethod: 'IN_APP'
    })
    expect(wrapper.get('[data-testid="quota-hint"]').text()).toContain('已保存')
    // 保存后右侧「模型用量」立即使用新配额，无需刷新页面。
    expect(wrapper.get('[data-testid="quota-panel"]').text()).toContain('500,000')
  })

  it('REQ-67 测试连通性：调用测试接口并展示成功结果', async () => {
    const wrapper = await mountPanel()
    testConnectionMock.mockResolvedValue({
      modelId: 1,
      success: true,
      latencyMs: 120,
      message: '连接成功，模型响应：OK'
    })

    await wrapper.get('[data-testid="model-test-1"]').trigger('click')
    await flushPromises()

    expect(testConnectionMock).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="model-test-result-1"]').text()).toContain('连接成功')
    expect(wrapper.get('[data-testid="model-test-result-1"]').text()).toContain('120ms')
  })

  it('REQ-67 删除模型：确认后调用删除接口并刷新列表与路由策略', async () => {
    const wrapper = await mountPanel()
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(true)

    await wrapper.get('[data-testid="model-delete-1"]').trigger('click')
    await flushPromises()

    expect(deleteMock).toHaveBeenCalledWith(1)
    expect(modelsMock).toHaveBeenCalledTimes(2)
    expect(policyMock).toHaveBeenCalledTimes(2)
    confirmSpy.mockRestore()
  })

  it('REQ-67 删除模型：取消确认时不调用删除接口', async () => {
    const wrapper = await mountPanel()
    const confirmSpy = vi.spyOn(window, 'confirm').mockReturnValue(false)

    await wrapper.get('[data-testid="model-delete-2"]').trigger('click')
    await flushPromises()

    expect(deleteMock).not.toHaveBeenCalled()
    confirmSpy.mockRestore()
  })
})
