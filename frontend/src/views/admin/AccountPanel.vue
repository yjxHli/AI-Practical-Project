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
</script>

<template>
  <section class="account-panel" data-testid="account-panel">
    <header class="panel__header">
      <div>
        <h2 class="panel__title">账号列表</h2>
        <p class="panel__sub">按角色与权限范围维护账号与数据权限</p>
      </div>
      <div class="panel__actions">
        <button class="btn" data-testid="account-refresh" type="button" @click="store.loadAccounts()">
          刷新
        </button>
        <button class="btn btn--primary" data-testid="new-account" type="button" @click="openCreate">
          新建账号
        </button>
      </div>
    </header>

    <p
      v-if="feedback"
      class="panel__feedback"
      :class="feedback.type === 'error' ? 'panel__feedback--error' : 'panel__feedback--success'"
      data-testid="account-feedback"
      role="alert"
    >
      {{ feedback.message }}
    </p>

    <p v-if="store.error" class="panel__feedback panel__feedback--error" data-testid="accounts-error" role="alert">
      账号列表加载失败：{{ store.error.message }}
      <span v-if="store.error.traceId">（traceId：{{ store.error.traceId }}）</span>
    </p>

    <section class="account-toolbar" data-testid="account-toolbar">
      <input
        v-model="store.keyword"
        data-testid="account-search"
        placeholder="搜索姓名 / 账号 / 部门 / 工号"
        @keyup.enter="applyFilters"
      />
      <select v-model="store.roleCode" data-testid="account-role-filter" aria-label="按角色筛选">
        <option value="">全部角色</option>
        <option v-for="role in ROLE_OPTIONS" :key="role.code" :value="role.code">
          {{ role.name }}
        </option>
      </select>
      <select v-model="store.status" data-testid="account-status-filter" aria-label="按状态筛选">
        <option value="">全部状态</option>
        <option value="ACTIVE">启用</option>
        <option value="DISABLED">停用</option>
      </select>
      <button class="btn btn--small" data-testid="account-search-submit" type="button" @click="applyFilters">
        查询
      </button>
      <button class="btn btn--small" data-testid="account-search-reset" type="button" @click="resetFilters">
        重置
      </button>
      <span class="account-toolbar__total" data-testid="account-total">共 {{ store.total }} 个账号</span>
    </section>

    <form
      v-if="formVisible"
      class="account-form"
      data-testid="account-form"
      @submit.prevent="submitForm"
    >
      <h3 class="account-form__title">{{ editingId === null ? '新建系统账号' : '维护账号' }}</h3>
      <div class="account-form__grid">
        <label class="field">
          <span>姓名</span>
          <input v-model="form.name" data-testid="field-name" required />
        </label>
        <label class="field">
          <span>登录账号</span>
          <input
            v-model="form.accountName"
            data-testid="field-account-name"
            :disabled="editingId !== null"
            required
          />
        </label>
        <label v-if="editingId === null" class="field">
          <span>初始密码</span>
          <input v-model="form.password" data-testid="field-password" type="password" required />
        </label>
        <label class="field">
          <span>工号/统一认证账号（仅展示）</span>
          <input v-model="form.employeeNo" data-testid="field-employee-no" required />
        </label>
        <label class="field">
          <span>所属部门</span>
          <input v-model="form.department" data-testid="field-department" required />
        </label>
        <label class="field">
          <span>所在城市</span>
          <input v-model="form.city" data-testid="field-city" required />
        </label>
        <label class="field">
          <span>角色</span>
          <select v-model="form.roleCode" data-testid="field-role" required>
            <option value="" disabled>请选择角色</option>
            <option v-for="role in ROLE_OPTIONS" :key="role.code" :value="role.code">
              {{ role.name }}
            </option>
          </select>
        </label>
        <label class="field">
          <span>数据范围</span>
          <select v-model="form.dataScope" data-testid="field-data-scope" required>
            <option value="" disabled>请选择数据范围</option>
            <option v-for="scope in DATA_SCOPE_OPTIONS" :key="scope.code" :value="scope.code">
              {{ scope.name }}
            </option>
          </select>
        </label>
        <label class="field field--wide">
          <span>权限说明</span>
          <textarea v-model="form.permissionNote" data-testid="field-permission-note" rows="2" />
        </label>
      </div>
      <p class="account-form__hint">
        所在城市将作为看板【本地】城市的判定依据；账号创建立即生效，停用与密码重置需复核通过后生效。
      </p>
      <div class="account-form__actions">
        <button class="btn btn--primary" data-testid="save-account" type="submit" :disabled="submitting">
          {{ submitting ? '提交中…' : '提交' }}
        </button>
        <button class="btn" type="button" @click="closeForm">取消</button>
      </div>
    </form>

    <form
      v-if="resetTargetId !== null"
      class="reset-form"
      data-testid="reset-password-form"
      @submit.prevent="submitReset"
    >
      <label class="field">
        <span>新密码（8 位以上且含字母与数字）</span>
        <input v-model="resetPasswordValue" data-testid="reset-password-input" type="password" required />
      </label>
      <div class="account-form__actions">
        <button class="btn btn--primary" data-testid="reset-password-submit" type="submit">确认重置</button>
        <button class="btn" type="button" @click="cancelReset">取消</button>
      </div>
    </form>

    <div class="table-wrapper">
      <table class="account-table">
        <thead>
          <tr>
            <th>账号 / 姓名</th>
            <th>部门</th>
            <th>角色</th>
            <th>数据范围</th>
            <th>最近登录</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="account in store.accounts" :key="account.id" :data-account-id="account.id">
            <td>
              <div class="identity">
                <strong>{{ account.name }}</strong>
                <span>{{ account.accountName }}</span>
                <small>{{ account.employeeNo }}</small>
              </div>
            </td>
            <td>
              <div class="identity">
                <span>{{ account.department }}</span>
                <small>{{ account.city }}</small>
              </div>
            </td>
            <td>{{ account.roleName }}</td>
            <td>{{ dataScopeLabel(account.dataScope) }}</td>
            <td>{{ formatTime(account.lastLoginAt) }}</td>
            <td>{{ account.status === 'ACTIVE' ? '启用' : '停用' }}</td>
            <td class="account-table__actions">
              <button class="btn btn--small" data-testid="edit-account" type="button" @click="openEdit(account)">
                编辑
              </button>
              <button class="btn btn--small" data-testid="toggle-status" type="button" @click="toggleStatus(account)">
                {{ account.status === 'ACTIVE' ? '停用' : '启用' }}
              </button>
              <button class="btn btn--small" data-testid="reset-password" type="button" @click="openReset(account)">
                重置密码
              </button>
              <button class="btn btn--small" data-testid="force-logout" type="button" @click="forceLogout(account)">
                强制下线
              </button>
            </td>
          </tr>
        </tbody>
      </table>
      <p v-if="store.loading" class="table-hint">加载中…</p>
      <p v-else-if="store.accounts.length === 0" class="table-hint">暂无账号</p>
    </div>

    <div class="pager" data-testid="account-pager">
      <button
        class="btn btn--small"
        type="button"
        :disabled="store.page <= 1"
        data-testid="account-prev-page"
        @click="changePage(store.page - 1)"
      >
        上一页
      </button>
      <span>第 {{ store.page }} / {{ totalPages }} 页</span>
      <button
        class="btn btn--small"
        type="button"
        :disabled="store.page >= totalPages"
        data-testid="account-next-page"
        @click="changePage(store.page + 1)"
      >
        下一页
      </button>
    </div>
  </section>
</template>

<style scoped>
.account-panel {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.panel__header {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.panel__title {
  margin: 0;
  font-size: 16px;
}

.panel__sub {
  margin: 4px 0 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.panel__actions {
  display: flex;
  gap: 8px;
}

.identity {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.identity span {
  color: var(--color-text, #1f2a3d);
}

.identity small {
  color: var(--color-text-muted, #7b8798);
  font-size: 11px;
}

.panel__feedback {
  margin: 0;
  padding: 10px 12px;
  border-radius: 6px;
  font-size: 13px;
}

.panel__feedback--success {
  background: rgba(77, 163, 255, 0.12);
  color: var(--color-accent, #4da3ff);
}

.panel__feedback--error {
  background: rgba(255, 107, 107, 0.12);
  color: #ff8f8f;
}

.btn {
  padding: 6px 12px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: transparent;
  color: var(--color-text, #e6edf7);
  cursor: pointer;
}

.btn--primary {
  border-color: var(--color-accent, #4da3ff);
  background: var(--color-accent, #4da3ff);
  color: #04101f;
  font-weight: 600;
}

.btn--small {
  padding: 4px 8px;
  margin: 0 4px 4px 0;
  font-size: 12px;
}

.account-form,
.reset-form {
  padding: 16px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
  background: rgba(16, 26, 46, 0.75);
}

.account-toolbar {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
}

.account-toolbar input,
.account-toolbar select {
  padding: 6px 10px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: var(--color-bg, #0b1220);
  color: var(--color-text, #e6edf7);
  font-size: 13px;
}

.account-toolbar__total {
  margin-left: auto;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.pager .btn:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.account-form__title {
  margin: 0 0 12px;
  font-size: 15px;
}

.account-form__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
  color: var(--color-text-muted, #a9b7cc);
}

.field--wide {
  grid-column: 1 / -1;
}

.field input,
.field select,
.field textarea {
  padding: 8px 10px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: var(--color-bg, #0b1220);
  color: var(--color-text, #e6edf7);
}

.field input:disabled {
  opacity: 0.6;
}

.account-form__hint {
  margin: 12px 0 0;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.account-form__actions {
  display: flex;
  gap: 8px;
  margin-top: 12px;
}

.reset-form {
  display: flex;
  align-items: flex-end;
  gap: 12px;
}

.table-wrapper {
  overflow-x: auto;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
}

.account-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.account-table th,
.account-table td {
  padding: 10px 12px;
  border-bottom: 1px solid var(--color-border, #1e2c47);
  text-align: left;
  white-space: nowrap;
}

.account-table th {
  color: var(--color-text-muted, #a9b7cc);
  font-weight: 500;
}

.account-table__actions {
  min-width: 240px;
}

.table-hint {
  margin: 0;
  padding: 16px;
  color: var(--color-text-muted, #a9b7cc);
  text-align: center;
}
</style>
