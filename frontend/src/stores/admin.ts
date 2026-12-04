import { ref } from 'vue'
import { defineStore } from 'pinia'
import {
  changeAccountStatus,
  createAccount,
  fetchAccounts,
  forceLogoutAccount,
  isApprovalSubmitted,
  resetAccountPassword,
  updateAccount,
  type AccountCreateCommand,
  type AccountStatus,
  type AccountUpdateCommand,
  type AccountVO,
  type ApprovalSubmitted
} from '../api/accounts'
import { toAsyncError, type AsyncErrorState } from '../composables/useAsyncState'

/**
 * 系统管理 Store：账号列表状态与账号管理动作协调（不写业务规则）。
 * Implements: plan.md#3.1 Store 职责、#3.2 /admin/accounts；
 * spec.md#REQ-02、AC-65、AC-73、REQ-74、AC-92。
 */

export const useAdminStore = defineStore('admin', () => {
  const accounts = ref<AccountVO[]>([])
  const total = ref(0)
  const page = ref(1)
  const size = ref(10)
  const keyword = ref('')
  const roleCode = ref('')
  const status = ref<AccountStatus | ''>('')
  const loading = ref(false)
  const error = ref<AsyncErrorState | null>(null)

  async function loadAccounts(targetPage = page.value, targetSize = size.value): Promise<void> {
    loading.value = true
    error.value = null
    try {
      const result = await fetchAccounts({
        page: targetPage,
        size: targetSize,
        keyword: keyword.value.trim() || undefined,
        roleCode: roleCode.value || undefined,
        status: status.value || undefined
      })
      accounts.value = result.records
      total.value = result.total
      page.value = result.current
      size.value = result.size
    } catch (cause) {
      error.value = toAsyncError(cause)
    } finally {
      loading.value = false
    }
  }

  /** 应用账号列表筛选：重置到第一页后重新查询。 */
  async function applyAccountFilters(): Promise<void> {
    await loadAccounts(1, size.value)
  }

  function resetAccountFilters(): void {
    keyword.value = ''
    roleCode.value = ''
    status.value = ''
  }

  /** 创建账号：立即生效，创建后刷新列表。 */
  async function create(command: AccountCreateCommand): Promise<AccountVO> {
    const created = await createAccount(command)
    await loadAccounts()
    return created
  }

  /** 维护账号：直接生效时刷新列表；角色/数据范围变更返回复核单。 */
  async function update(
    id: number,
    command: AccountUpdateCommand
  ): Promise<AccountVO | ApprovalSubmitted> {
    const result = await updateAccount(id, command)
    if (!isApprovalSubmitted(result)) {
      await loadAccounts()
    }
    return result
  }

  /** 启停账号：启用直接刷新列表；停用返回复核单。 */
  async function changeStatus(id: number, status: AccountStatus): Promise<ApprovalSubmitted | null> {
    const result = await changeAccountStatus(id, status)
    if (result === null) {
      await loadAccounts()
    }
    return result
  }

  /** 密码重置：返回复核单，待复核不刷新列表。 */
  function resetPassword(id: number, newPassword: string): Promise<ApprovalSubmitted> {
    return resetAccountPassword(id, newPassword)
  }

  /** 强制下线：直接生效并刷新列表。 */
  async function forceLogout(id: number): Promise<void> {
    await forceLogoutAccount(id)
    await loadAccounts()
  }

  return {
    accounts,
    total,
    page,
    size,
    keyword,
    roleCode,
    status,
    loading,
    error,
    loadAccounts,
    applyAccountFilters,
    resetAccountFilters,
    create,
    update,
    changeStatus,
    resetPassword,
    forceLogout
  }
})
