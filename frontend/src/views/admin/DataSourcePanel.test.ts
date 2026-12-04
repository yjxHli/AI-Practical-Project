import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  fetchCollectExecutions,
  fetchCollectTasks,
  runCollectTask,
  type CollectExecution,
  type CollectTask
} from '../../api/collect'
import DataSourcePanel from './DataSourcePanel.vue'

/**
 * 系统管理-数据源配置测试（REQ-75/AC-93）。
 * 依据：spec.md#REQ-75、AC-93；plan.md#3.1 /admin 数据源配置。
 */

vi.mock('vue-router', () => ({ useRouter: () => ({ push: vi.fn() }) }))

vi.mock('../../api/collect', () => ({
  fetchCollectTasks: vi.fn(),
  fetchCollectExecutions: vi.fn(),
  runCollectTask: vi.fn()
}))

const tasksMock = vi.mocked(fetchCollectTasks)
const executionsMock = vi.mocked(fetchCollectExecutions)
const runMock = vi.mocked(runCollectTask)

const TASKS: CollectTask[] = [
  {
    id: 1,
    taskName: '智慧就业接口',
    sourceChannel: '就业中心',
    sourceType: 'FILE',
    targetUrl: 'https://example.com/jobs.xlsx',
    frequency: 'DAILY',
    incremental: true,
    enabled: true,
    createdBy: '42'
  },
  {
    id: 2,
    taskName: '历史报告归档',
    sourceChannel: '产业报告',
    sourceType: 'TEMPLATE',
    targetUrl: null,
    frequency: 'MONTHLY',
    incremental: false,
    enabled: false,
    createdBy: '42'
  }
]

const EXECUTIONS: CollectExecution[] = [
  {
    taskCode: 'CT-001',
    collectStatus: 'SUCCESS',
    fetchedBytes: 1024,
    totalRecords: 8,
    errorMessage: null,
    createdAt: '2026-11-12T01:20:00'
  }
]

async function mountPanel() {
  tasksMock.mockResolvedValue(TASKS)
  executionsMock.mockResolvedValue(EXECUTIONS)
  runMock.mockResolvedValue({ runId: 88 })
  const wrapper = mount(DataSourcePanel)
  await flushPromises()
  return wrapper
}

beforeEach(() => {
  vi.clearAllMocks()
})

describe('DataSourcePanel 数据源配置', () => {
  it('REQ-75 展示采集任务数据源、类型、频率、最近同步与启停状态', async () => {
    const wrapper = await mountPanel()

    expect(tasksMock).toHaveBeenCalled()
    expect(executionsMock).toHaveBeenCalledWith(1)
    expect(executionsMock).toHaveBeenCalledWith(2)

    const rows = wrapper.findAll('[data-testid="datasource-row"]')
    expect(rows).toHaveLength(2)
    expect(rows[0]?.text()).toContain('智慧就业接口')
    expect(rows[0]?.text()).toContain('文件拉取')
    expect(rows[0]?.text()).toContain('每日')
    expect(rows[0]?.text()).toContain('2026-11-12 01:20')
    expect(rows[0]?.text()).toContain('启用')
    expect(rows[1]?.text()).toContain('停用')
  })

  it('AC-93 立即同步触发采集并刷新数据源状态', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="datasource-run"]').trigger('click')
    await flushPromises()

    expect(runMock).toHaveBeenCalledWith(1)
    expect(tasksMock).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[data-testid="datasource-message"]').text()).toContain('88')
  })

  it('AC-93 执行记录可展开查看成功状态与导入量', async () => {
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="datasource-executions"]').trigger('click')

    const records = wrapper.findAll('[data-testid="datasource-execution"]')
    expect(records).toHaveLength(1)
    expect(records[0]?.text()).toContain('成功')
    expect(records[0]?.text()).toContain('导入 8 条')
  })
})
