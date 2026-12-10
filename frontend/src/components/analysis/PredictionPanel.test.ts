import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchPrediction, type PredictionVO } from '../../api/prediction'
import { ApiError } from '../../types/api'
import PredictionPanel from './PredictionPanel.vue'

/**
 * T308：需求预测 Tab 测试。
 * 依据：spec.md#REQ-72、AC-98；plan.md#3.1 /analysis（第 4 Tab）。
 */

vi.mock('../../api/prediction', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/prediction')>()
  return {
    ...actual,
    fetchPrediction: vi.fn()
  }
})

const predictionMock = vi.mocked(fetchPrediction)

const QUARTER_RESULT: PredictionVO = {
  periodType: 'QUARTER',
  targetPeriod: '2027Q1',
  predictedValue: 23.4,
  trendDirection: 'UP',
  growthHint: '预计下一季度月均岗位需求较最新月增长 5.0%',
  mape: 6.8,
  mapeWithinThreshold: true,
  mapeNote: '回测 MAPE 6.8% 达标（≤20%）',
  modelVersion: 'stat-ts-v1',
  generatedAt: '2026-11-28T10:30:00'
}

async function mountPanel() {
  predictionMock.mockResolvedValue(QUARTER_RESULT)
  const wrapper = mount(PredictionPanel)
  await flushPromises()
  return wrapper
}

describe('PredictionPanel 需求预测', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-98 默认加载下一季度预测：展示预测值/趋势/增长提示/MAPE/模型版本/生成时间', async () => {
    const wrapper = await mountPanel()

    expect(predictionMock).toHaveBeenCalledWith(expect.objectContaining({ horizon: 'QUARTER' }))
    expect(wrapper.get('[data-testid="prediction-value"]').text()).toContain('23.4')
    expect(wrapper.get('[data-testid="prediction-trend"]').text()).toContain('升')
    expect(wrapper.get('[data-testid="prediction-hint"]').text()).toContain('增长')
    expect(wrapper.get('[data-testid="prediction-mape"]').text()).toContain('6.8')
    expect(wrapper.get('[data-testid="prediction-note"]').text()).toContain('达标')
    expect(wrapper.get('[data-testid="prediction-version"]').text()).toContain('stat-ts-v1')
    expect(wrapper.get('[data-testid="prediction-generated-at"]').text())
      .toContain('2026-11-28T10:30:00')
    expect(wrapper.get('[data-testid="prediction-target-period"]').text()).toContain('2027Q1')
  })

  it('AC-98 切换下一年：以同一筛选条件重新预测', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="prediction-region"]').setValue('南京')
    await wrapper.get('[data-testid="prediction-industry"]').setValue('互联网')
    await wrapper.get('[data-testid="prediction-job-family"]').setValue('SOFTWARE_RD')
    await wrapper.get('[data-testid="prediction-horizon-year"]').trigger('click')
    await flushPromises()

    expect(predictionMock).toHaveBeenLastCalledWith({
      horizon: 'YEAR',
      region: '南京',
      industry: '互联网',
      jobFamily: 'SOFTWARE_RD'
    })
  })

  it('AC-98 区域/行业/岗位族筛选联动：查询使用当前筛选条件', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="prediction-region"]').setValue('苏州')
    await wrapper.get('[data-testid="prediction-industry"]').setValue('软件和信息技术服务业')
    await wrapper.get('[data-testid="prediction-job-family"]').setValue('DATA_AI')
    await wrapper.get('[data-testid="prediction-query"]').trigger('click')
    await flushPromises()

    expect(predictionMock).toHaveBeenLastCalledWith({
      horizon: 'QUARTER',
      region: '苏州',
      industry: '软件和信息技术服务业',
      jobFamily: 'DATA_AI'
    })
  })

  it('AC-98 数据不足：显式提示，不展示伪造预测值', async () => {
    predictionMock.mockRejectedValue(new ApiError('PARAM_INVALID',
      '数据不足：至少需要 8 个月的有效职位数据，实际 3 个月', 400))
    const wrapper = mount(PredictionPanel)
    await flushPromises()

    expect(wrapper.get('[data-testid="prediction-message"]').text()).toContain('数据不足')
    expect(wrapper.find('[data-testid="prediction-value"]').exists()).toBe(false)
  })

  it('AC-98 ai-service 不可用：显式展示 503 错误，不降级为历史/空值', async () => {
    predictionMock.mockRejectedValue(new ApiError('SERVICE_UNAVAILABLE',
      'ai-service 预测调用失败：HTTP 503', 503))
    const wrapper = mount(PredictionPanel)
    await flushPromises()

    expect(wrapper.get('[data-testid="prediction-message"]').text()).toContain('503')
    expect(wrapper.find('[data-testid="prediction-value"]').exists()).toBe(false)
  })

  it('AC-98 周期切换与筛选条件保留：切换后筛选输入不丢失', async () => {
    const wrapper = await mountPanel()
    await wrapper.get('[data-testid="prediction-region"]').setValue('南京')
    await wrapper.get('[data-testid="prediction-industry"]').setValue('互联网')

    await wrapper.get('[data-testid="prediction-horizon-year"]').trigger('click')
    await flushPromises()

    expect((wrapper.get('[data-testid="prediction-region"]').element as HTMLInputElement).value)
      .toBe('南京')
    expect((wrapper.get('[data-testid="prediction-industry"]').element as HTMLInputElement).value)
      .toBe('互联网')
  })
})
