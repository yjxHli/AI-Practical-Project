import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { defineComponent } from 'vue'
import { exportAbnormalRecords } from '../../api/imports'
import StepValidatePanel from './StepValidatePanel.vue'

/**
 * T325：步骤3 数据质量校验结果面板测试（AC-56/AC-80）。
 * 复用批次结果面板、异常记录导出、进入自动分析入口。
 */

vi.mock('../../api/imports', () => ({
  exportAbnormalRecords: vi.fn()
}))

const exportAbnormalMock = vi.mocked(exportAbnormalRecords)

const ImportResultPanelStub = defineComponent({
  props: { taskId: { type: Number, required: true } },
  setup() {
    return () => null
  }
})

function mountPanel() {
  return mount(StepValidatePanel, {
    props: { taskId: 7 },
    global: {
      stubs: { ImportResultPanel: ImportResultPanelStub }
    }
  })
}

beforeEach(() => {
  vi.clearAllMocks()
  Object.defineProperty(URL, 'createObjectURL', { value: vi.fn(() => 'blob:mock'), configurable: true })
  Object.defineProperty(URL, 'revokeObjectURL', { value: vi.fn(), configurable: true })
})

describe('StepValidatePanel', () => {
  it('AC-56 展示校验结果面板并携带任务主键，进入自动分析触发事件', async () => {
    const wrapper = mountPanel()

    expect(wrapper.get('[data-testid="step-validate"]').text()).toContain('数据质量校验结果')

    await wrapper.get('[data-testid="to-analysis"]').trigger('click')
    expect(wrapper.emitted('to-analysis')).toHaveLength(1)
  })

  it('AC-80 导出异常记录调用批次异常导出接口', async () => {
    exportAbnormalMock.mockResolvedValue(new Blob(['csv']))
    const wrapper = mountPanel()

    await wrapper.get('[data-testid="export-abnormal"]').trigger('click')
    await flushPromises()

    expect(exportAbnormalMock).toHaveBeenCalledWith(7)
  })

  it('AC-80 导出失败显式展示错误文案', async () => {
    exportAbnormalMock.mockRejectedValue(new Error('导出失败'))
    const wrapper = mountPanel()

    await wrapper.get('[data-testid="export-abnormal"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="export-error"]').text()).toContain('导出失败')
  })
})
