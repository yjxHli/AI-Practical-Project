import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  createCollectTask,
  createManualRecord,
  deleteCollectTask,
  fetchCollectExecutions,
  fetchCollectTasks,
  runCollectTask,
  updateCollectTask
} from '../../api/collect'
import { useAuthStore } from '../../stores/auth'
import CollectPanel from './CollectPanel.vue'

/**
 * T298：采集任务与手工补录测试。
 * 依据：spec.md#REQ-75、REQ-03、AC-93、AC-95；plan.md#3.2 /collect-tasks、/records/manual。
 */

vi.mock('../../api/collect', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/collect')>()
  return {
    ...actual,
    fetchCollectTasks: vi.fn(),
    createCollectTask: vi.fn(),
    updateCollectTask: vi.fn(),
    deleteCollectTask: vi.fn(),
    fetchCollectExecutions: vi.fn(),
    runCollectTask: vi.fn(),
    createManualRecord: vi.fn()
  }
})

const fetchTasksMock = vi.mocked(fetchCollectTasks)
const createTaskMock = vi.mocked(createCollectTask)
const updateTaskMock = vi.mocked(updateCollectTask)
const deleteTaskMock = vi.mocked(deleteCollectTask)
const executionsMock = vi.mocked(fetchCollectExecutions)
const runTaskMock = vi.mocked(runCollectTask)
const createManualMock = vi.mocked(createManualRecord)

const TASKS = [
  {
    id: 1,
    taskName: '每日岗位文件',
    sourceChannel: '公开数据源',
    sourceType: 'FILE',
    targetUrl: 'https://data.example.com/jobs.xlsx',
    frequency: 'DAILY',
    incremental: true,
    enabled: true,
    createdBy: 'analyst'
  }
]

async function mountPanel(permissions: string[] = ['数据导入']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '数据分析员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  fetchTasksMock.mockResolvedValue(TASKS)
  const wrapper = mount(CollectPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

async function fillManualForm(wrapper: Awaited<ReturnType<typeof mountPanel>>, withSource: boolean) {
  await wrapper.get('[data-testid="manual-company"]').setValue('南京星辰科技有限公司')
  await wrapper.get('[data-testid="manual-job"]').setValue('Java 开发工程师')
  await wrapper.get('[data-testid="manual-location"]').setValue('南京')
  await wrapper.get('[data-testid="manual-publish-date"]').setValue('2026-11-20')
  if (withSource) {
    await wrapper.get('[data-testid="manual-source-channel"]').setValue('BOSS直聘')
    await wrapper.get('[data-testid="manual-source-url"]').setValue('https://example.com/job/1')
  }
}

describe('CollectPanel 采集任务与手工补录', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-93 无“数据导入”权限点时不展示采集功能', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="collect-panel"]').exists()).toBe(false)
    expect(fetchTasksMock).not.toHaveBeenCalled()
  })

  it('AC-93 采集任务列表与新增：保存后刷新列表', async () => {
    createTaskMock.mockResolvedValue({ ...TASKS[0], id: 2, taskName: '每周岗位文件' })
    const wrapper = await mountPanel()

    expect(wrapper.get('[data-testid="collect-task-row"]').text()).toContain('每日岗位文件')

    await wrapper.get('[data-testid="collect-new"]').trigger('click')
    await wrapper.get('[data-testid="collect-name"]').setValue('每周岗位文件')
    await wrapper.get('[data-testid="collect-source"]').setValue('公开数据源')
    await wrapper.get('[data-testid="collect-target"]').setValue('https://data.example.com/weekly.xlsx')
    await wrapper.get('[data-testid="collect-form"]').trigger('submit')

    expect(createTaskMock).toHaveBeenCalledWith(expect.objectContaining({
      taskName: '每周岗位文件',
      sourceChannel: '公开数据源',
      sourceType: 'FILE',
      targetUrl: 'https://data.example.com/weekly.xlsx',
      frequency: 'DAILY',
      enabled: true
    }))
    expect(wrapper.get('[data-testid="collect-message"]').text()).toContain('采集任务已保存')
  })

  it('AC-93 编辑采集任务：回显并调用修改接口', async () => {
    updateTaskMock.mockResolvedValue(TASKS[0])
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="collect-edit"]').trigger('click')
    expect((wrapper.get('[data-testid="collect-name"]').element as HTMLInputElement).value)
      .toBe('每日岗位文件')

    await wrapper.get('[data-testid="collect-name"]').setValue('每日岗位文件（新）')
    await wrapper.get('[data-testid="collect-form"]').trigger('submit')

    expect(updateTaskMock).toHaveBeenCalledWith(1, expect.objectContaining({
      taskName: '每日岗位文件（新）'
    }))
  })

  it('AC-93 手动触发与执行记录：展示执行结果与失败原因', async () => {
    runTaskMock.mockResolvedValue({ runId: 21 })
    executionsMock.mockResolvedValue([
      {
        taskCode: 'IMP-20261128-001',
        collectStatus: 'FAILED',
        fetchedBytes: null,
        totalRecords: null,
        errorMessage: '下载超时',
        createdAt: '2026-11-28T10:00:00'
      }
    ])
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="collect-run"]').trigger('click')
    expect(runTaskMock).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="collect-message"]').text()).toContain('21')

    await wrapper.get('[data-testid="collect-executions"]').trigger('click')
    await flushPromises()
    expect(executionsMock).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="collect-executions-list"]').text()).toContain('下载超时')
  })

  it('AC-95 手工补录：来源渠道与原始链接必填，缺失时不提交', async () => {
    const wrapper = await mountPanel()

    await fillManualForm(wrapper, false)
    await wrapper.get('[data-testid="manual-form"]').trigger('submit')

    expect(createManualMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="manual-message"]').text()).toContain('来源渠道')
  })

  it('AC-95 手工补录成功：提交来源渠道/原始链接并回显记录编号', async () => {
    createManualMock.mockResolvedValue({
      id: 101,
      taskId: null,
      companyName: '南京星辰科技有限公司',
      jobName: 'Java 开发工程师',
      workCity: '南京',
      publishDate: '2026-11-20',
      industryCategory: '软件和信息技术服务业',
      sourceChannel: 'BOSS直聘',
      collectedAt: '2026-11-28T10:30:00',
      sourceUrl: 'https://example.com/job/1'
    })
    const wrapper = await mountPanel()

    await fillManualForm(wrapper, true)
    await wrapper.get('[data-testid="manual-industry"]').setValue('软件和信息技术服务业')
    await wrapper.get('[data-testid="manual-form"]').trigger('submit')
    await flushPromises()

    expect(createManualMock).toHaveBeenCalledWith(expect.objectContaining({
      companyName: '南京星辰科技有限公司',
      jobName: 'Java 开发工程师',
      workLocation: '南京',
      publishDate: '2026-11-20',
      sourceChannel: 'BOSS直聘',
      sourceUrl: 'https://example.com/job/1',
      industry: '软件和信息技术服务业'
    }))
    expect(wrapper.get('[data-testid="manual-message"]').text()).toContain('101')
  })
})
