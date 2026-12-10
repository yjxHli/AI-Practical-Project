import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { fetchImportTasks, retryTagging, type ImportTaskListItem } from '../../api/imports'
import TaskList from './TaskList.vue'

/**
 * T102：任务列表与状态展示测试（五态可视化、失败诊断与重试、超时删除提示、任务搜索）。
 * 依据：spec.md#REQ-06、AC-55、AC-79；plan.md#3.2 GET /imports/tasks、POST ai-tagging/retry。
 */

vi.mock('../../api/imports', () => ({
  fetchImportTasks: vi.fn(),
  retryTagging: vi.fn()
}))

const fetchImportTasksMock = vi.mocked(fetchImportTasks)
const retryTaggingMock = vi.mocked(retryTagging)

function task(overrides: Partial<ImportTaskListItem>): ImportTaskListItem {
  return {
    id: 1,
    taskCode: 'IMP-20261127-001',
    fileName: 'jobs.xlsx',
    totalRecords: 120,
    status: 'PENDING',
    createdAt: '2026-11-27T10:00:00',
    ...overrides
  }
}

async function mountList(records: ImportTaskListItem[], total = records.length) {
  fetchImportTasksMock.mockResolvedValue({ records, total })
  const wrapper = mount(TaskList)
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('TaskList', () => {
  it('AC-79 五态状态可视化：待处理/已处理/分析中/已完成/失败均按统一状态模型展示', async () => {
    const wrapper = await mountList([
      task({ id: 1, status: 'PENDING' }),
      task({ id: 2, status: 'PROCESSED' }),
      task({ id: 3, status: 'ANALYZING' }),
      task({ id: 4, status: 'COMPLETED' }),
      task({ id: 5, status: 'FAILED' })
    ])

    expect(wrapper.get('[data-testid="status-1"]').text()).toBe('待处理')
    expect(wrapper.get('[data-testid="status-2"]').text()).toBe('已处理')
    expect(wrapper.get('[data-testid="status-3"]').text()).toBe('分析中')
    expect(wrapper.get('[data-testid="status-4"]').text()).toBe('已完成')
    expect(wrapper.get('[data-testid="status-5"]').text()).toBe('失败')
  })

  it('AC-55 失败任务显式诊断与重试入口：仅失败任务展示重试，重试后重新加载列表', async () => {
    retryTaggingMock.mockResolvedValue(null)
    fetchImportTasksMock.mockResolvedValue({
      records: [task({ id: 5, status: 'FAILED' }), task({ id: 6, status: 'COMPLETED' })],
      total: 2
    })
    const wrapper = mount(TaskList)
    await flushPromises()

    expect(wrapper.find('[data-testid="retry-6"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="failure-hint-5"]').text()).toContain('重试')

    await wrapper.get('[data-testid="retry-5"]').trigger('click')
    await flushPromises()

    expect(retryTaggingMock).toHaveBeenCalledWith(5)
    expect(wrapper.get('[data-testid="task-list-feedback"]').text()).toContain('已重新提交')
  })

  it('AC-55 待处理超时删除提示：超过 30 分钟的待处理任务显式提示将被自动删除', async () => {
    const stale = new Date(Date.now() - 31 * 60 * 1000).toISOString()
    const fresh = new Date(Date.now() - 10 * 60 * 1000).toISOString()
    const wrapper = await mountList([
      task({ id: 1, status: 'PENDING', createdAt: stale }),
      task({ id: 2, status: 'PENDING', createdAt: fresh })
    ])

    expect(wrapper.get('[data-testid="timeout-hint-1"]').text()).toContain('30 分钟')
    expect(wrapper.find('[data-testid="timeout-hint-2"]').exists()).toBe(false)
  })

  it('AC-80 已导入任务可查看结果，待处理任务可继续确认映射', async () => {
    const wrapper = await mountList([
      task({ id: 1, status: 'PENDING' }),
      task({ id: 2, status: 'PROCESSED' }),
      task({ id: 3, status: 'ANALYZING' }),
      task({ id: 4, status: 'COMPLETED' }),
      task({ id: 5, status: 'FAILED' })
    ])

    expect(wrapper.find('[data-testid="resume-1"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="view-result-1"]').exists()).toBe(false)
    expect(wrapper.find('[data-testid="view-result-2"]').exists()).toBe(true)
    expect(wrapper.find('[data-testid="view-result-5"]').exists()).toBe(false)

    await wrapper.get('[data-testid="resume-1"]').trigger('click')
    await wrapper.get('[data-testid="view-result-4"]').trigger('click')
    await wrapper.get('[data-testid="view-result-3"]').trigger('click')

    expect(wrapper.emitted('resume-mapping')?.[0]).toEqual([1])
    expect(wrapper.emitted('view-result')?.[0]).toEqual([4, 'IMP-20261127-001'])
    expect(wrapper.emitted('view-result')?.[1]).toEqual([3, 'IMP-20261127-001'])
  })

  it('AC-58 任务搜索：按关键词与状态查询并展示匹配结果', async () => {
    const wrapper = await mountList([task({ id: 1, taskCode: 'IMP-20261127-001' })])
    fetchImportTasksMock.mockResolvedValue({
      records: [task({ id: 5, taskCode: 'IMP-20261127-009', fileName: 'jobs-failed.xlsx', status: 'FAILED' })],
      total: 1
    })

    await wrapper.get('[data-testid="task-search"]').setValue('jobs-failed')
    await wrapper.get('[data-testid="status-filter"]').setValue('FAILED')
    await wrapper.get('[data-testid="task-search-submit"]').trigger('click')
    await flushPromises()

    expect(fetchImportTasksMock).toHaveBeenLastCalledWith({ keyword: 'jobs-failed', status: 'FAILED' })
    expect(wrapper.text()).toContain('IMP-20261127-009')
  })
})
