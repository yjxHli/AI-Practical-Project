import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ExportActions from './ExportActions.vue'

/**
 * T272：前端导出入口测试（AC-89/90/91）。
 * PDF/Excel 二选、下载触发、失败显式提示；只读组件仅导出、无修改入口。
 * Implements: spec.md#REQ-73；plan.md#3.2 报告导出。
 */

const createObjectURL = vi.fn(() => 'blob:mock')
const revokeObjectURL = vi.fn()

beforeEach(() => {
  vi.clearAllMocks()
  Object.assign(URL, { createObjectURL, revokeObjectURL })
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {})
})

afterEach(() => {
  vi.restoreAllMocks()
})

describe('ExportActions 导出按钮组', () => {
  it('AC-89/90/91 选择 PDF：调用导出处理器并触发 PDF 文件下载', async () => {
    const handler = vi.fn().mockResolvedValue(new Blob(['pdf']))
    const wrapper = mount(ExportActions, {
      props: { handler, filenameBase: 'report-RPT-20261130-001' }
    })

    await wrapper.get('[data-testid="export-pdf"]').trigger('click')
    await flushPromises()

    expect(handler).toHaveBeenCalledWith('pdf')
    expect(createObjectURL).toHaveBeenCalled()
    const anchor = vi.mocked(HTMLAnchorElement.prototype.click)
      .mock.instances[0] as unknown as HTMLAnchorElement
    expect(anchor.download).toBe('report-RPT-20261130-001.pdf')
    expect(wrapper.find('[data-testid="export-error"]').exists()).toBe(false)
  })

  it('AC-89/90/91 选择 Excel：调用导出处理器并触发 xlsx 文件下载', async () => {
    const handler = vi.fn().mockResolvedValue(new Blob(['excel']))
    const wrapper = mount(ExportActions, {
      props: { handler, filenameBase: 'dashboard-2026Q3' }
    })

    await wrapper.get('[data-testid="export-excel"]').trigger('click')
    await flushPromises()

    expect(handler).toHaveBeenCalledWith('excel')
    const anchor = vi.mocked(HTMLAnchorElement.prototype.click)
      .mock.instances[0] as unknown as HTMLAnchorElement
    expect(anchor.download).toBe('dashboard-2026Q3.xlsx')
  })

  it('AC-89/90/91 导出失败：显式提示错误，不静默失败', async () => {
    const handler = vi.fn().mockRejectedValue(new Error('当前筛选条件下无统计数据'))
    const wrapper = mount(ExportActions, {
      props: { handler, filenameBase: 'suggestions-20261130' }
    })

    await wrapper.get('[data-testid="export-pdf"]').trigger('click')
    await flushPromises()

    expect(wrapper.get('[data-testid="export-error"]').text()).toContain('无统计数据')
  })

  it('AC-89/90/91 只读角色可导出：按钮不隐藏，且仅有两个导出入口（无修改入口）', () => {
    const wrapper = mount(ExportActions, {
      props: { handler: vi.fn(), filenameBase: 'report-1' }
    })

    expect(wrapper.find('[data-testid="export-pdf"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="export-excel"]').exists()).toBe(true)
    expect(wrapper.findAll('button')).toHaveLength(2)
  })
})
