import { flushPromises, mount } from '@vue/test-utils'
import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import {
  changeAccountStatus,
  createAccount,
  fetchAccounts,
  forceLogoutAccount,
  resetAccountPassword,
  updateAccount
} from '../../api/accounts'
import AccountPanel from './AccountPanel.vue'

/**
 * T049：账号管理功能区测试。
 * 依据：spec.md#REQ-02、AC-65、AC-73、REQ-74、AC-92；plan.md#3.2 /admin/accounts 系列（v3.21.1 复核口径）。
 */

vi.mock('../../api/accounts', async (importOriginal) => {
  const actual = await importOriginal<typeof import('../../api/accounts')>()
  return {
    ...actual,
    fetchAccounts: vi.fn(),
    createAccount: vi.fn(),
    updateAccount: vi.fn(),
    changeAccountStatus: vi.fn(),
    resetAccountPassword: vi.fn(),
    forceLogoutAccount: vi.fn()
  }
})

const fetchAccountsMock = vi.mocked(fetchAccounts)
const createAccountMock = vi.mocked(createAccount)
const updateAccountMock = vi.mocked(updateAccount)
const changeAccountStatusMock = vi.mocked(changeAccountStatus)
const resetAccountPasswordMock = vi.mocked(resetAccountPassword)
const forceLogoutAccountMock = vi.mocked(forceLogoutAccount)

const ACCOUNTS = [
  {
    id: 1,
    accountName: 'zhangsan',
    name: '张三',
    employeeNo: 'E001',
    department: '计算机与软件学院',
    city: '南京',
    roleCode: 'DATA_ANALYST',
    roleName: '数据分析员',
    dataScope: 'SCHOOL',
    permissionNote: '数据导入',
    status: 'ACTIVE' as const,
    lastLoginAt: '2026-11-26T09:00:00'
  },
  {
    id: 2,
    accountName: 'lisi',
    name: '李四',
    employeeNo: 'E002',
    department: '人工智能学院',
    city: '苏州',
    roleCode: 'TEACHER',
    roleName: '教师',
    dataScope: 'READONLY',
    permissionNote: '资源下载',
    status: 'DISABLED' as const,
    lastLoginAt: null
  }
]

async function mountPanel() {
  const pinia = createPinia()
  setActivePinia(pinia)
  fetchAccountsMock.mockResolvedValue({ records: ACCOUNTS, total: ACCOUNTS.length, size: 10, current: 1 })
  const wrapper = mount(AccountPanel, { global: { plugins: [pinia] } })
  await flushPromises()
  return { wrapper }
}

async function fillCreateForm(wrapper: Awaited<ReturnType<typeof mountPanel>>['wrapper']): Promise<void> {
  await wrapper.get('[data-testid="new-account"]').trigger('click')
  await wrapper.get('[data-testid="field-name"]').setValue('王五')
  await wrapper.get('[data-testid="field-account-name"]').setValue('wangwu')
  await wrapper.get('[data-testid="field-password"]').setValue('Passw0rd1')
  await wrapper.get('[data-testid="field-employee-no"]').setValue('E003')
  await wrapper.get('[data-testid="field-department"]').setValue('计算机与软件学院')
  await wrapper.get('[data-testid="field-city"]').setValue('南京')
  await wrapper.get('[data-testid="field-role"]').setValue('DATA_ANALYST')
  await wrapper.get('[data-testid="field-data-scope"]').setValue('SCHOOL')
  await wrapper.get('[data-testid="field-permission-note"]').setValue('数据导入')
}

beforeEach(() => {
  localStorage.clear()
  vi.clearAllMocks()
})

describe('AccountPanel', () => {
  it('展示账号列表（账号、姓名、角色、状态、最近登录）', async () => {
    const { wrapper } = await mountPanel()

    expect(fetchAccountsMock).toHaveBeenCalledWith({
      page: 1,
      size: 10,
      keyword: undefined,
      roleCode: undefined,
      status: undefined
    })
    const firstRow = wrapper.get('[data-account-id="1"]')
    expect(firstRow.text()).toContain('zhangsan')
    expect(firstRow.text()).toContain('张三')
    expect(firstRow.text()).toContain('数据分析员')
    expect(firstRow.text()).toContain('启用')
    expect(wrapper.get('[data-account-id="2"]').text()).toContain('停用')
  })

  it('创建表单包含九个字段（含工号仅展示与所在城市）', async () => {
    const { wrapper } = await mountPanel()
    await wrapper.get('[data-testid="new-account"]').trigger('click')

    const fieldIds = [
      'field-name',
      'field-account-name',
      'field-password',
      'field-employee-no',
      'field-department',
      'field-city',
      'field-role',
      'field-data-scope',
      'field-permission-note'
    ]
    fieldIds.forEach((id) => expect(wrapper.find(`[data-testid="${id}"]`).exists()).toBe(true))
    expect(wrapper.get('[data-testid="field-city"]').text()).not.toContain('待选择')
    expect(wrapper.text()).toContain('【本地】城市的判定依据')
  })

  it('AC-65 创建账号：立即生效启用并刷新列表', async () => {
    createAccountMock.mockResolvedValue({
      ...ACCOUNTS[0],
      id: 3,
      accountName: 'wangwu',
      name: '王五'
    })
    const { wrapper } = await mountPanel()
    await fillCreateForm(wrapper)

    await wrapper.get('[data-testid="account-form"]').trigger('submit')
    await flushPromises()

    expect(createAccountMock).toHaveBeenCalledWith({
      name: '王五',
      accountName: 'wangwu',
      password: 'Passw0rd1',
      employeeNo: 'E003',
      department: '计算机与软件学院',
      city: '南京',
      roleCode: 'DATA_ANALYST',
      dataScope: 'SCHOOL',
      permissionNote: '数据导入'
    })
    const feedback = wrapper.get('[data-testid="account-feedback"]').text()
    expect(feedback).toContain('账号已创建并启用')
    expect(fetchAccountsMock).toHaveBeenCalledTimes(2)
  })

  it('AC-73 创建账号提交所在城市，提示作为看板【本地】城市判定依据', async () => {
    createAccountMock.mockResolvedValue({
      ...ACCOUNTS[0],
      id: 4,
      accountName: 'wangwu',
      name: '王五'
    })
    const { wrapper } = await mountPanel()
    await fillCreateForm(wrapper)

    await wrapper.get('[data-testid="account-form"]').trigger('submit')
    await flushPromises()

    expect(createAccountMock.mock.calls[0][0].city).toBe('南京')
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('【本地】城市')
  })

  it('AC-65 停用账号：提交复核，提示通过后立即禁止访问并清除会话', async () => {
    changeAccountStatusMock.mockResolvedValue({ approvalId: 101 })
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="1"] [data-testid="toggle-status"]').trigger('click')
    await flushPromises()

    expect(changeAccountStatusMock).toHaveBeenCalledWith(1, 'DISABLED')
    const feedback = wrapper.get('[data-testid="account-feedback"]').text()
    expect(feedback).toContain('停用申请已提交复核')
    expect(feedback).toContain('立即禁止访问')
    expect(feedback).toContain('清除会话')
  })

  it('启用账号直接生效并刷新列表', async () => {
    changeAccountStatusMock.mockResolvedValue(null)
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="2"] [data-testid="toggle-status"]').trigger('click')
    await flushPromises()

    expect(changeAccountStatusMock).toHaveBeenCalledWith(2, 'ACTIVE')
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('已启用')
    expect(fetchAccountsMock).toHaveBeenCalledTimes(2)
  })

  it('维护普通资料直接保存并刷新列表', async () => {
    updateAccountMock.mockResolvedValue({ ...ACCOUNTS[0], department: '软件工程系' })
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="1"] [data-testid="edit-account"]').trigger('click')
    await wrapper.get('[data-testid="field-department"]').setValue('软件工程系')
    await wrapper.get('[data-testid="account-form"]').trigger('submit')
    await flushPromises()

    expect(updateAccountMock).toHaveBeenCalledWith(1, {
      name: '张三',
      employeeNo: 'E001',
      department: '软件工程系',
      city: '南京',
      roleCode: 'DATA_ANALYST',
      dataScope: 'SCHOOL',
      permissionNote: '数据导入'
    })
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('账号资料已保存')
    expect(fetchAccountsMock).toHaveBeenCalledTimes(2)
  })

  it('角色或数据范围变更提交复核（AC-92 口径）', async () => {
    updateAccountMock.mockResolvedValue({ approvalId: 102 })
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="1"] [data-testid="edit-account"]').trigger('click')
    await wrapper.get('[data-testid="field-role"]').setValue('TEACHER')
    await wrapper.get('[data-testid="account-form"]').trigger('submit')
    await flushPromises()

    expect(updateAccountMock).toHaveBeenCalled()
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('角色或数据范围变更已提交复核')
  })

  it('密码重置提交复核，提示通过后需重新登录', async () => {
    resetAccountPasswordMock.mockResolvedValue({ approvalId: 103 })
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="1"] [data-testid="reset-password"]').trigger('click')
    await wrapper.get('[data-testid="reset-password-input"]').setValue('NewPass123')
    await wrapper.get('[data-testid="reset-password-form"]').trigger('submit')
    await flushPromises()

    expect(resetAccountPasswordMock).toHaveBeenCalledWith(1, 'NewPass123')
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('密码重置已提交复核')
  })

  it('强制下线直接生效并提示会话已清除', async () => {
    forceLogoutAccountMock.mockResolvedValue(undefined)
    const { wrapper } = await mountPanel()

    await wrapper.get('[data-account-id="1"] [data-testid="force-logout"]').trigger('click')
    await flushPromises()

    expect(forceLogoutAccountMock).toHaveBeenCalledWith(1)
    expect(wrapper.get('[data-testid="account-feedback"]').text()).toContain('已强制下线')
  })
})
