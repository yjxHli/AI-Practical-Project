<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  DATA_SCOPE_OPTIONS,
  ROLE_OPTIONS,
  isApprovalSubmitted,
  type AccountCreateCommand,
  type AccountVO
} from '../../api/accounts'
import { useAdminStore } from '../../stores/admin'
import { ApiError } from '../../types/api'

/**
 * 账号管理功能区：列表、创建、维护、启停、密码重置、强制下线。
 * Implements: spec.md#REQ-02、AC-65、AC-73；plan.md#3.2 /admin/accounts（v3.21.1）、#3.1 Store 职责。
 * 说明：创建/停用/密码重置/角色与数据范围变更按 REQ-74/AC-92 提交复核，通过后生效。
 */

const store = useAdminStore()

const formVisible = ref(false)
const editingId = ref<number | null>(null)
const submitting = ref(false)
const feedback = ref<{ type: 'success' | 'error'; message: string } | null>(null)

const resetTargetId = ref<number | null>(null)
const resetPasswordValue = ref('')

const form = reactive<AccountCreateCommand>(emptyForm())

const totalPages = computed(() => Math.max(1, Math.ceil(store.total / store.size)))

onMounted(() => {
  void store.loadAccounts()
})

async function applyFilters(): Promise<void> {
  await store.applyAccountFilters()
}

async function resetFilters(): Promise<void> {
  store.resetAccountFilters()
  await store.loadAccounts(1, store.size)
}

async function changePage(target: number): Promise<void> {
  if (target < 1 || target > totalPages.value) {
    return
  }
  await store.loadAccounts(target, store.size)
}

function emptyForm(): AccountCreateCommand {
  return {
    name: '',
    accountName: '',
    password: '',
    employeeNo: '',
    department: '',
    city: '',
    roleCode: '',
    dataScope: '',
    permissionNote: ''
  }
}

function openCreate(): void {
  editingId.value = null
  Object.assign(form, emptyForm())
  formVisible.value = true
  feedback.value = null
}

/** 供系统管理页顶部“新增账号”按钮调用。 */
defineExpose({ openCreate })

function openEdit(account: AccountVO): void {
  editingId.value = account.id
  Object.assign(form, {
    name: account.name,
    accountName: account.accountName,
    password: '',
    employeeNo: account.employeeNo,
    department: account.department,
    city: account.city,
    roleCode: account.roleCode,
    dataScope: account.dataScope,
    permissionNote: account.permissionNote
  })
  formVisible.value = true
  feedback.value = null
}

function closeForm(): void {
  formVisible.value = false
  editingId.value = null
}

function setError(cause: unknown): void {
  feedback.value = {
    type: 'error',
    message: cause instanceof ApiError ? cause.message : '操作失败，请稍后重试'
  }
}

async function submitForm(): Promise<void> {
  if (submitting.value) {
    return
  }
  submitting.value = true
  feedback.value = null
  try {
    if (editingId.value === null) {
      await store.create({ ...form })
      feedback.value = {
        type: 'success',
        message: '账号已创建并启用，所在城市将作为看板【本地】城市判定依据'
      }
    } else {
      const { name, employeeNo, department, city, roleCode, dataScope, permissionNote } = form
      const result = await store.update(editingId.value, {
        name,
        employeeNo,
        department,
        city,
        roleCode,
        dataScope,
        permissionNote
      })
      feedback.value = isApprovalSubmitted(result)
        ? { type: 'success', message: '角色或数据范围变更已提交复核，复核通过后立即生效' }
        : { type: 'success', message: '账号资料已保存' }
    }
    closeForm()
  } catch (cause) {
    setError(cause)
  } finally {
    submitting.value = false
  }
}

async function toggleStatus(account: AccountVO): Promise<void> {
  feedback.value = null
  try {
    if (account.status === 'ACTIVE') {
      await store.changeStatus(account.id, 'DISABLED')
      feedback.value = {
        type: 'success',
        message: '停用申请已提交复核：复核通过后立即禁止访问并清除会话'
      }
    } else {
      await store.changeStatus(account.id, 'ACTIVE')
      feedback.value = { type: 'success', message: '账号已启用' }
    }
  } catch (cause) {
    setError(cause)
  }
}

function openReset(account: AccountVO): void {
  resetTargetId.value = account.id
  resetPasswordValue.value = ''
  feedback.value = null
}

function cancelReset(): void {
  resetTargetId.value = null
  resetPasswordValue.value = ''
}

async function submitReset(): Promise<void> {
  if (resetTargetId.value === null) {
    return
  }
  try {
    await store.resetPassword(resetTargetId.value, resetPasswordValue.value)
    feedback.value = {
      type: 'success',
      message: '密码重置已提交复核：复核通过后该账号需重新登录'
    }
    cancelReset()
  } catch (cause) {
    setError(cause)
  }
}

async function forceLogout(account: AccountVO): Promise<void> {
  feedback.value = null
  try {
    await store.forceLogout(account.id)
    feedback.value = { type: 'success', message: '已强制下线，该账号会话已清除' }
  } catch (cause) {
    setError(cause)
  }
}

function dataScopeLabel(code: string): string {
  return DATA_SCOPE_OPTIONS.find((option) => option.code === code)?.name ?? code
}

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

/** 角色徽标配色（对齐原型角色色块）。 */
function roleBadgeClass(code: string): string {
  switch (code) {
    case 'SYS_ADMIN':
    case 'SUPER_ADMIN':
      return 'bg-[#f7f2e9] text-[#8a682f]'
    case 'SEC_ADMIN':
      return 'bg-[#eaf7f1] text-[#177f59]'
    case 'AUDITOR':
    case 'TEACHER':
      return 'bg-[#f1f0fa] text-[#5a5ca5]'
    case 'MAJOR_LEADER':
      return 'bg-[#eef5fb] text-[#2c6288]'
    case 'DATA_ANALYST':
      return 'bg-[#eaf4fc] text-[#2c6489]'
    default:
      return 'bg-[#f1f5f8] text-[#4e6a80]'
  }
}

/** 头像圆形色块配色（按角色区分）。 */
function avatarClass(code: string): string {
  switch (code) {
    case 'SYS_ADMIN':
    case 'SUPER_ADMIN':
      return 'bg-[#fef3c7] text-[#8d641c]'
    case 'SEC_ADMIN':
      return 'bg-[#dcfce7] text-[#226c50]'
    case 'AUDITOR':
      return 'bg-[#ede9fe] text-[#6557a0]'
    case 'MAJOR_LEADER':
      return 'bg-[#dbeafe] text-[#1a5b8c]'
    case 'TEACHER':
      return 'bg-[#dcfce7] text-[#226c50]'
    case 'DATA_ANALYST':
      return 'bg-[#e0f2fe] text-[#1e6289]'
    default:
      return 'bg-[#f1f5f9] text-[#687d8e]'
  }
}
</script>

<template>
  <section data-testid="account-panel">
    <header class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
      <div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">账号列表</h3>
        <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按角色分配数据范围与功能权限</p>
      </div>
      <div class="flex items-center gap-2">
        <span class="text-[9px] text-[#8a99a7]">显示 <span data-testid="account-total">{{ store.total }}</span> 个账号</span>
        <button
          class="h-7 rounded border border-[#d6e2ec] bg-white px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc]"
          data-testid="account-refresh"
          type="button"
          @click="store.loadAccounts()"
        >
          刷新
        </button>
        <button
          class="flex h-7 items-center gap-1 rounded bg-[#eef6fc] px-2.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]"
          data-testid="new-account"
          type="button"
          @click="openCreate"
        >
          <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
          新增
        </button>
      </div>
    </header>

    <p
      v-if="feedback"
      class="mx-4 mt-2 rounded-sm px-3 py-2 text-[9px]"
      :class="feedback.type === 'error'
        ? 'border border-[#efc7c3] bg-[#fdf4f3] text-[#a8382f]'
        : 'border border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'"
      data-testid="account-feedback"
      role="alert"
    >
      {{ feedback.message }}
    </p>

    <p
      v-if="store.error"
      class="mx-4 mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]"
      data-testid="accounts-error"
      role="alert"
    >
      账号列表加载失败：{{ store.error.message }}
      <span v-if="store.error.traceId">（traceId：{{ store.error.traceId }}）</span>
    </p>

    <section class="flex flex-wrap items-center gap-2 border-b border-[#edf2f7] bg-[#fbfcfd] px-4 py-2" data-testid="account-toolbar">
      <div class="flex h-7 min-w-[170px] items-center gap-1.5 rounded border border-[#d8e3ed] bg-white px-2">
        <svg class="ic text-[13px] text-[#8999a8]" aria-hidden="true"><use href="#i-magnifer-linear" /></svg>
        <input
          v-model="store.keyword"
          class="h-full w-full border-0 bg-transparent p-0 text-[10px] text-[#344d62] outline-none placeholder:text-[#a0acb8]"
          data-testid="account-search"
          placeholder="搜索姓名 / 账号 / 部门 / 工号"
          @keyup.enter="applyFilters"
        />
      </div>
      <select
        v-model="store.roleCode"
        class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[9px] text-[#425c71] outline-none"
        data-testid="account-role-filter"
        aria-label="按角色筛选"
      >
        <option value="">全部角色</option>
        <option v-for="role in ROLE_OPTIONS" :key="role.code" :value="role.code">
          {{ role.name }}
        </option>
      </select>
      <select
        v-model="store.status"
        class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[9px] text-[#425c71] outline-none"
        data-testid="account-status-filter"
        aria-label="按状态筛选"
      >
        <option value="">全部状态</option>
        <option value="ACTIVE">启用</option>
        <option value="DISABLED">停用</option>
      </select>
      <button
        class="h-7 rounded bg-[#0f5b96] px-3 text-[9px] font-medium text-white hover:bg-[#0b4a7a]"
        data-testid="account-search-submit"
        type="button"
        @click="applyFilters"
      >
        查询
      </button>
      <button
        class="h-7 rounded border border-[#d3dfe9] bg-white px-3 text-[9px] text-[#5e7284] hover:bg-[#f7fafc]"
        data-testid="account-search-reset"
        type="button"
        @click="resetFilters"
      >
        重置
      </button>
    </section>

    <div class="overflow-x-auto">
      <table class="w-full min-w-[760px] border-collapse text-left">
        <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
          <tr>
            <th class="px-3 py-2.5 font-medium">账号 / 姓名</th>
            <th class="px-3 py-2.5 font-medium">部门</th>
            <th class="px-3 py-2.5 font-medium">角色</th>
            <th class="px-3 py-2.5 font-medium">数据范围</th>
            <th class="px-3 py-2.5 font-medium">最近登录</th>
            <th class="px-3 py-2.5 font-medium">状态</th>
            <th class="px-3 py-2.5 text-right font-medium">操作</th>
          </tr>
        </thead>
        <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
          <tr v-for="account in store.accounts" :key="account.id" :data-account-id="account.id" class="hover:bg-[#fafcfe]">
            <td class="px-3 py-2.5">
              <div class="flex items-center gap-2">
                <span class="grid h-6 w-6 place-items-center rounded-full text-[9px] font-semibold" :class="avatarClass(account.roleCode)">
                  {{ account.name.slice(0, 1) }}
                </span>
                <div>
                  <div class="font-medium text-[#2c4a60]">{{ account.name }}</div>
                  <div class="text-[8px] text-[#94a2af]">{{ account.accountName }}</div>
                </div>
              </div>
            </td>
            <td class="px-3 py-2.5">
              <div>{{ account.department }}</div>
              <div class="text-[8px] text-[#94a2af]">{{ account.city }}</div>
            </td>
            <td class="px-3 py-2.5">
              <span class="rounded-sm px-1.5 py-0.5 text-[8px]" :class="roleBadgeClass(account.roleCode)">{{ account.roleName }}</span>
            </td>
            <td class="px-3 py-2.5">{{ dataScopeLabel(account.dataScope) }}</td>
            <td class="px-3 py-2.5 text-[#75899a]">{{ formatTime(account.lastLoginAt) }}</td>
            <td class="px-3 py-2.5">
              <span
                class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                :class="account.status === 'ACTIVE'
                  ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                  : 'border-[#dae2ea] bg-[#f5f7f9] text-[#748696]'"
              >
                {{ account.status === 'ACTIVE' ? '启用' : '停用' }}
              </span>
            </td>
            <td class="px-3 py-2.5">
              <div class="flex flex-wrap items-center justify-end gap-1.5">
                <button class="text-[8.5px] text-[#236a9b] hover:underline" data-testid="edit-account" type="button" @click="openEdit(account)">
                  编辑
                </button>
                <button class="text-[8.5px] text-[#236a9b] hover:underline" data-testid="toggle-status" type="button" @click="toggleStatus(account)">
                  {{ account.status === 'ACTIVE' ? '停用' : '启用' }}
                </button>
                <button class="text-[8.5px] text-[#236a9b] hover:underline" data-testid="reset-password" type="button" @click="openReset(account)">
                  重置密码
                </button>
                <button class="text-[8.5px] text-[#236a9b] hover:underline" data-testid="force-logout" type="button" @click="forceLogout(account)">
                  强制下线
                </button>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-if="store.loading" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">加载中…</p>
      <p v-else-if="store.accounts.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">暂无账号</p>
    </div>

    <div class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
      <span>账号数据由统一身份认证同步 · 停用账号保留历史操作记录</span>
      <div class="flex items-center gap-2" data-testid="account-pager">
        <button
          class="h-6 rounded border border-[#d6e2ec] bg-white px-2 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-40"
          type="button"
          :disabled="store.page <= 1"
          data-testid="account-prev-page"
          @click="changePage(store.page - 1)"
        >
          上一页
        </button>
        <span>第 {{ store.page }} / {{ totalPages }} 页</span>
        <button
          class="h-6 rounded border border-[#d6e2ec] bg-white px-2 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-40"
          type="button"
          :disabled="store.page >= totalPages"
          data-testid="account-next-page"
          @click="changePage(store.page + 1)"
        >
          下一页
        </button>
      </div>
    </div>

    <div v-if="formVisible" class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6">
      <div class="w-full max-w-[540px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">{{ editingId === null ? '新增系统账号' : '维护账号' }}</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">账号信息将同步至统一身份认证，初始密码由系统发送</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" aria-label="关闭" @click="closeForm">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form data-testid="account-form" class="p-5" @submit.prevent="submitForm">
          <div class="grid grid-cols-1 gap-3 sm:grid-cols-2">
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">姓名</span>
              <input v-model="form.name" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-name" required />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">登录账号</span>
              <input v-model="form.accountName" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none disabled:opacity-60" data-testid="field-account-name" :disabled="editingId !== null" required />
            </label>
            <label v-if="editingId === null" class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">初始密码</span>
              <input v-model="form.password" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-password" type="password" required />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">工号/统一认证账号（仅展示）</span>
              <input v-model="form.employeeNo" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-employee-no" required />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">所属部门</span>
              <input v-model="form.department" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-department" required />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">所在城市</span>
              <input v-model="form.city" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-city" required />
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">角色</span>
              <select v-model="form.roleCode" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-role" required>
                <option value="" disabled>请选择角色</option>
                <option v-for="role in ROLE_OPTIONS" :key="role.code" :value="role.code">
                  {{ role.name }}
                </option>
              </select>
            </label>
            <label class="block">
              <span class="text-[10px] font-medium text-[#536b7e]">数据范围</span>
              <select v-model="form.dataScope" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="field-data-scope" required>
                <option value="" disabled>请选择数据范围</option>
                <option v-for="scope in DATA_SCOPE_OPTIONS" :key="scope.code" :value="scope.code">
                  {{ scope.name }}
                </option>
              </select>
            </label>
            <label class="col-span-full block">
              <span class="text-[10px] font-medium text-[#536b7e]">权限说明</span>
              <textarea v-model="form.permissionNote" class="mt-1.5 w-full rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[10px] text-[#344d62] outline-none" data-testid="field-permission-note" rows="2" />
            </label>
          </div>
          <div class="mt-3 flex items-start gap-1.5 rounded-sm bg-[#f4f8fc] px-3 py-2 text-[8.5px] leading-4 text-[#718596]">
            <svg class="ic mt-0.5 shrink-0 text-[11px] text-[#2b7a6a]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
            <span>所在城市将作为看板【本地】城市的判定依据；账号创建立即生效，停用与密码重置需复核通过后生效。</span>
          </div>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="closeForm">
              取消
            </button>
            <button class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60" data-testid="save-account" type="submit" :disabled="submitting">
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-user-plus-linear" /></svg>
              {{ submitting ? '提交中…' : '提交' }}
            </button>
          </div>
        </form>
      </div>
    </div>

    <div v-if="resetTargetId !== null" class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6">
      <div class="w-full max-w-[430px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">重置登录密码</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">提交后进入复核流程，复核通过后该账号需重新登录</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" aria-label="关闭" @click="cancelReset">
            <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form data-testid="reset-password-form" class="p-5" @submit.prevent="submitReset">
          <label class="block">
            <span class="text-[10px] font-medium text-[#536b7e]">新密码（6 位以上）</span>
            <input v-model="resetPasswordValue" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none" data-testid="reset-password-input" type="password" required />
          </label>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" @click="cancelReset">
              取消
            </button>
            <button class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]" data-testid="reset-password-submit" type="submit">
              确认重置
            </button>
          </div>
        </form>
      </div>
    </div>
  </section>
</template>
