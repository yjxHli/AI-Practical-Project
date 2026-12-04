import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  approveApproval,
  fetchApprovals,
  rejectApproval,
  type ApprovalVO
} from '../../api/approvals'
import { useAuthStore } from '../../stores/auth'
import { ApiError } from '../../types/api'
import ApprovalPanel from './ApprovalPanel.vue'

/**
 * 关键操作复核功能区测试。
 * 依据：spec.md#REQ-74、AC-92；plan.md#3.2 /api/v1/admin/approvals。
 */

vi.mock('../../api/approvals', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/approvals')>()
  return {
    ...actual,
    fetchApprovals: vi.fn(),
    approveApproval: vi.fn(),
    rejectApproval: vi.fn()
  }
})

const fetchMock = vi.mocked(fetchApprovals)
const approveMock = vi.mocked(approveApproval)
const rejectMock = vi.mocked(rejectApproval)

const PENDING_ITEMS: ApprovalVO[] = [
  {
    approvalId: 7,
    operationType: 'ACCOUNT_DISABLE',
    operationTypeName: '账号停用',
    payload: '{"accountId":3}',
    submitterId: 3,
    reviewerId: null,
    status: 'PENDING',
    statusName: '待复核',
    reviewComment: null,
    createdAt: '2026-12-04T01:02:49',
    reviewedAt: null
  }
]

async function mountPanel(permissions: string[] = ['关键操作复核'], failure?: unknown) {
  const pinia = createPinia()
  setActivePinia(pinia)
  const auth = useAuthStore(pinia)
  auth.user = { role: '安全管理员', permissions, dataScope: '全系统', city: '南京' }
  auth.token = 'jwt-token'
  if (failure) {
    fetchMock.mockRejectedValue(failure)
  } else {
    fetchMock.mockResolvedValue({ records: PENDING_ITEMS, total: 1, size: 10, current: 1 })
  }
  const wrapper = mount(ApprovalPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return wrapper
}

describe('ApprovalPanel 关键操作复核', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('AC-92 无“关键操作复核”权限点时不展示功能区', async () => {
    const wrapper = await mountPanel([])

    expect(wrapper.find('[data-testid="approval-panel"]').exists()).toBe(false)
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('AC-92 默认加载待复核列表并展示复核单', async () => {
    const wrapper = await mountPanel()

    expect(fetchMock).toHaveBeenCalledWith('PENDING', 1, 10)
    const row = wrapper.get('[data-testid="approval-row-7"]')
    expect(row.text()).toContain('账号停用')
    expect(row.text()).toContain('待复核')
    expect(row.text()).toContain('2026-12-04 01:02:49')
  })

  it('AC-92 复核通过：调用通过接口并提示已复核', async () => {
    approveMock.mockResolvedValue(undefined)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="approval-approve-7"]').trigger('click')
    await flushPromises()

    expect(approveMock).toHaveBeenCalledWith(7)
    expect(wrapper.get('[data-testid="approval-message"]').text()).toContain('已复核通过')
  })

  it('AC-92 驳回原因必填：空原因拒绝提交，填写后随结论提交', async () => {
    rejectMock.mockResolvedValue(undefined)
    const wrapper = await mountPanel()

    await wrapper.get('[data-testid="approval-reject-7"]').trigger('click')
    await wrapper.get('[data-testid="approval-reject-submit"]').trigger('click')
    await flushPromises()
    expect(rejectMock).not.toHaveBeenCalled()
    expect(wrapper.get('[data-testid="approval-reject-error"]').text()).toContain('请填写驳回原因')

    await wrapper.get('[data-testid="approval-reject-comment"]').setValue('不允许停用')
    await wrapper.get('[data-testid="approval-reject-submit"]').trigger('click')
    await flushPromises()

    expect(rejectMock).toHaveBeenCalledWith(7, '不允许停用')
    expect(wrapper.find('[data-testid="approval-reject-dialog"]').exists()).toBe(false)
    expect(wrapper.get('[data-testid="approval-message"]').text()).toContain('已驳回')
  })

  it('AC-92 加载失败：显式展示后端错误', async () => {
    const wrapper = await mountPanel(
      ['关键操作复核'],
      new ApiError('FORBIDDEN', '无权限执行该操作', 403)
    )

    expect(wrapper.get('[data-testid="approval-error"]').text()).toContain('无权限执行该操作')
  })
})
