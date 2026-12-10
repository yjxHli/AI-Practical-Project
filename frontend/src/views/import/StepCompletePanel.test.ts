import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchImportAnalysis, fetchImportResult } from '../../api/imports'
import StepCompletePanel from './StepCompletePanel.vue'

/**
 * T325：步骤5 完成摘要测试（AC-80）。
 * 任务编号、有效记录、数据质量与继续导入事件。
 */

vi.mock('../../api/imports', () => ({
  fetchImportAnalysis: vi.fn(),
  fetchImportResult: vi.fn()
}))

const fetchAnalysisMock = vi.mocked(fetchImportAnalysis)
const fetchResultMock = vi.mocked(fetchImportResult)

async function mountPanel() {
  fetchAnalysisMock.mockResolvedValue({
    taskCode: 'IMP-20261112-018',
    status: 'COMPLETED',
    stages: [],
    skillTagTotal: 326,
    jobCategoryCount: 86,
    dataQualityRate: 97.8,
    modelVersion: 'v3.6',
    topSkills: [],
    aiAnalysis: null,
    aiStatus: 'OK',
    aiMessage: null
  })
  fetchResultMock.mockResolvedValue({
    totalRecords: 328640,
    validRecords: 321376,
    duplicateRecords: 4862,
    missingFieldRecords: 2402,
    jobPage: { records: [], total: 0 },
    quality: {
      requiredFieldCompleteRate: 99.2,
      duplicateJobCount: 4862,
      abnormalSalaryCount: 126,
      tagNormalizationRate: 91.8
    }
  })
  const wrapper = mount(StepCompletePanel, {
    props: { taskId: 7 },
    global: { stubs: { RouterLink: true } }
  })
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('StepCompletePanel', () => {
  it('AC-80 展示任务编号、有效记录与数据质量', async () => {
    const wrapper = await mountPanel()

    expect(wrapper.get('[data-testid="step-complete"]').text()).toContain('数据导入与分析已完成')
    expect(wrapper.get('[data-testid="complete-task-code"]').text()).toBe('IMP-20261112-018')
    expect(wrapper.get('[data-testid="complete-valid-records"]').text()).toBe('321376')
    expect(wrapper.get('[data-testid="complete-quality"]').text()).toBe('97.8%')
  })

  it('AC-80 继续导入触发 restart 事件', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="restart-import"]').trigger('click')
    expect(wrapper.emitted('restart')).toHaveLength(1)
  })
})
