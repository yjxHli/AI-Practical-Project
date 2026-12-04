import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { exportAuditReport, fetchLoginRecords, fetchOperationLogs } from '../../api/audit'
import { useAuthStore } from '../../stores/auth'
import AuditPanel from './AuditPanel.vue'

/**
 * T053：审计日志功能区测试。
 * 依据：spec.md#REQ-24、REQ-25、AC-30、AC-66；plan.md v2.4 页面裁决（系统管理页按钮展开，无独立路由）。
 */

vi.mock('../../api/audit', () => ({
  fetchOperationLogs: vi.fn(),
  fetchLoginRecords: vi.fn(),
  exportAuditReport: vi.fn()
}))

const operationLogsMock = vi.mocked(fetchOperationLogs)
const loginRecordsMock = vi.mocked(fetchLoginRecords)
const exportMock = vi.mocked(exportAuditReport)

const OPERATION_LOGS = [
  {
    id: 1,
    accountId: 1,
    employeeNo: 'E001',
    accountName: 'zhangsan',
    operateTime: '2026-11-26T09:00:00',
    operateContent: '创建账号 王五',
    requestPath: '/api/v1/admin/accounts',
    traceId: 'trace-1'
  }
]

const LOGIN_RECORDS = [
  {
    id: 2,
    accountName: 'zhangsan',
    employeeNo: 'E001',
    loginResult: 'SUCCESS',
    clientInfo: '127.0.0.1',
    operateTime: '2026-11-26T09:01:00',
    operateContent: '登录成功',
    traceId: 'trace-2'
  }
]

async function mountPanel(permissions: string[] = ['审计查看', '审计导出']) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const authStore = useAuthStore(pinia)
  authStore.user = { role: '审计员', permissions, dataScope: '全系统', city: '南京' }
  authStore.token = 'jwt-token'

  operationLogsMock.mockResolvedValue({ records: OPERATION_LOGS, total: 1, size: 10, current: 1 })
  loginRecordsMock.mockResolvedValue({ records: LOGIN_RECORDS, total: 1, size: 10, current: 1 })
  exportMock.mockResolvedValue(new Blob(['audit'], { type: 'text/csv' }))

  const wrapper = mount(AuditPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return { wrapper }
}

async function expand(wrapper: Awaited<ReturnType<typeof mountPanel>>['wrapper']): Promise<void> {
  await wrapper.get('[data-testid="audit-toggle"]').trigger('click')
  await flushPromises()
}

beforeEach(() => {
  localStorage.clear()
  vi.clearAllMocks()
  Object.defineProperty(URL, 'createObjectURL', {
    configurable: true,
    writable: true,
    value: vi.fn(() => 'blob:audit-report')
  })
  Object.defineProperty(URL, 'revokeObjectURL', {
    configurable: true,
    writable: true,
    value: vi.fn()
  })
  vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined)
})

describe('AuditPanel', () => {
  it('AC-30 审计日志为功能按钮：默认收起，点击展开操作日志与登录审计列表', async () => {
    const { wrapper } = await mountPanel()

    expect(wrapper.find('[data-testid="audit-content"]').exists()).toBe(false)

    await expand(wrapper)

    expect(wrapper.find('[data-testid="audit-content"]').exists()).toBe(true)
    expect(operationLogsMock).toHaveBeenCalledOnce()
    expect(loginRecordsMock).toHaveBeenCalledOnce()
    expect(wrapper.get('[data-testid="audit-content"]').text()).toContain('创建账号 王五')
  })

  it('AC-30 只读展示操作日志，无编辑/删除入口', async () => {
    const { wrapper } = await mountPanel()
    await expand(wrapper)

    const content = wrapper.get('[data-testid="audit-content"]')
    expect(content.text()).toContain('zhangsan')
    expect(content.text()).toContain('/api/v1/admin/accounts')
    const buttonLabels = content.findAll('button').map((button) => button.text())
    expect(buttonLabels).not.toContain('编辑')
    expect(buttonLabels).not.toContain('删除')
  })

  it('AC-66 切换登录审计：展示登录结果、客户端与操作内容（时间倒序由后端保证）', async () => {
    const { wrapper } = await mountPanel()
    await expand(wrapper)

    await wrapper.get('[data-testid="view-login"]').trigger('click')

    const content = wrapper.get('[data-testid="audit-content"]').text()
    expect(content).toContain('登录成功')
    expect(content).toContain('127.0.0.1')
    expect(content).toContain('SUCCESS')
  })

  it('AC-30 审计报表导出：按类型与时间范围调用导出接口并反馈成功', async () => {
    const { wrapper } = await mountPanel()
    await expand(wrapper)

    await wrapper.get('[data-testid="export-type"]').setValue('LOGIN')
    await wrapper.get('[data-testid="export-range"]').setValue('30')
    await wrapper.get('[data-testid="export-submit"]').trigger('click')
    await flushPromises()

    expect(exportMock).toHaveBeenCalledWith({ type: 'LOGIN', range: 30 })
    expect(wrapper.get('[data-testid="export-feedback"]').text()).toContain('审计报表已导出')
    expect(URL.createObjectURL).toHaveBeenCalledOnce()
  })

  it('无审计导出权限点时仅保留只读查看，不展示导出入口', async () => {
    const { wrapper } = await mountPanel(['审计查看'])
    await expand(wrapper)

    expect(wrapper.find('[data-testid="export-submit"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="audit-content"]').text()).toContain('创建账号 王五')
  })
})
