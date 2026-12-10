<script setup lang="ts">
import { computed, ref } from 'vue'
import {
  exportAuditReport,
  fetchLoginRecords,
  fetchOperationLogs,
  type AuditLogVO,
  type AuditReportType,
  type LoginRecordVO
} from '../../api/audit'
import { usePermission } from '../../composables/usePermission'
import { toAsyncError, type AsyncErrorState } from '../../composables/useAsyncState'
import { ApiError } from '../../types/api'

/**
 * 审计日志功能区：系统管理页内按钮展开（操作日志/登录审计/审计报表导出），只读无修改入口。
 * Implements: spec.md#REQ-24、REQ-25、AC-30、AC-66；
 * plan.md v2.4 页面裁决（功能按钮展开，无独立 /audit 路由）、#3.2 /api/v1/audit/**。
 */

const { can } = usePermission()

const PAGE_SIZE = 10

const expanded = ref(false)
const activeView = ref<'OPERATION' | 'LOGIN'>('OPERATION')
const operationLogs = ref<AuditLogVO[]>([])
const loginRecords = ref<LoginRecordVO[]>([])
const operationPage = ref(1)
const loginPage = ref(1)
const operationTotal = ref(0)
const loginTotal = ref(0)
const loading = ref(false)
const loadError = ref<AsyncErrorState | null>(null)

const operationPages = computed(() => Math.max(1, Math.ceil(operationTotal.value / PAGE_SIZE)))
const loginPages = computed(() => Math.max(1, Math.ceil(loginTotal.value / PAGE_SIZE)))

const exportType = ref<AuditReportType>('OPERATION')
const exportRange = ref(90)
const exporting = ref(false)
const exportFeedback = ref<{ type: 'success' | 'error'; message: string } | null>(null)

async function loadLogs(): Promise<void> {
  loading.value = true
  loadError.value = null
  try {
    const [operationResult, loginResult] = await Promise.all([
      fetchOperationLogs(undefined, operationPage.value, PAGE_SIZE),
      fetchLoginRecords(undefined, loginPage.value, PAGE_SIZE)
    ])
    operationLogs.value = operationResult.records
    operationTotal.value = operationResult.total
    loginRecords.value = loginResult.records
    loginTotal.value = loginResult.total
  } catch (cause) {
    loadError.value = toAsyncError(cause)
  } finally {
    loading.value = false
  }
}

/** 审计日志翻页（操作日志/登录审计各自独立分页）。 */
async function changePage(delta: number): Promise<void> {
  if (activeView.value === 'OPERATION') {
    const next = operationPage.value + delta
    if (next < 1 || next > operationPages.value) {
      return
    }
    operationPage.value = next
  } else {
    const next = loginPage.value + delta
    if (next < 1 || next > loginPages.value) {
      return
    }
    loginPage.value = next
  }
  await loadLogs()
}

async function toggle(): Promise<void> {
  expanded.value = !expanded.value
  if (expanded.value && operationLogs.value.length === 0 && loginRecords.value.length === 0) {
    await loadLogs()
  }
}

async function submitExport(): Promise<void> {
  if (exporting.value) {
    return
  }
  exporting.value = true
  exportFeedback.value = null
  try {
    const blob = await exportAuditReport({ type: exportType.value, range: exportRange.value })
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = 'audit-report.csv'
    link.click()
    URL.revokeObjectURL(url)
    exportFeedback.value = { type: 'success', message: '审计报表已导出' }
  } catch (cause) {
    exportFeedback.value = {
      type: 'error',
      message: cause instanceof ApiError ? cause.message : '导出失败，请稍后重试'
    }
  } finally {
    exporting.value = false
  }
}

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}

/** 操作内容的分类色块（与原型日志分类标签一致）。 */
function logCategory(content: string | null): { label: string; cls: string } {
  const text = content ?? ''
  if (text.includes('停用')) {
    return { label: '停用', cls: 'bg-[#fbeef0] text-[#a04452]' }
  }
  if (text.includes('账号')) {
    return { label: '账号', cls: 'bg-[#eef5fb] text-[#2c6288]' }
  }
  if (text.includes('权限') || text.includes('角色')) {
    return { label: '权限', cls: 'bg-[#f1f0fa] text-[#5a5ca5]' }
  }
  if (text.includes('数据源')) {
    return { label: '数据源', cls: 'bg-[#f7f2e9] text-[#8a682f]' }
  }
  if (text.includes('标签')) {
    return { label: '标签', cls: 'bg-[#f2fbf7] text-[#177f59]' }
  }
  if (text.includes('模型') || text.includes('配额')) {
    return { label: '模型', cls: 'bg-[#eef5fb] text-[#2c6288]' }
  }
  if (text.includes('导出')) {
    return { label: '导出', cls: 'bg-[#f7f2e9] text-[#8a682f]' }
  }
  if (text.includes('导入')) {
    return { label: '导入', cls: 'bg-[#eef5fb] text-[#2c6288]' }
  }
  return { label: '操作', cls: 'bg-[#f1f5f8] text-[#4e6a80]' }
}
</script>

<template>
  <section>
    <header class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] bg-[#fbfcfd] px-4 py-2.5">
      <button
        class="flex h-7 items-center gap-1.5 rounded border border-[#cfdbe8] bg-white px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc]"
        data-testid="audit-toggle"
        type="button"
        @click="toggle"
      >
        <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-document-text-linear" /></svg>
        审计日志{{ expanded ? '（收起）' : '' }}
      </button>
      <p class="text-[9px] text-[#8b9aa9]">审计日志只读，不可编辑或删除；仅保留最近 90 天。</p>
    </header>

    <div v-if="expanded" class="audit-content" data-testid="audit-content">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] bg-[#fbfdff] px-4 py-2">
        <div class="flex items-center gap-1.5">
          <button
            class="h-7 rounded px-2.5 text-[9px]"
            :class="activeView === 'OPERATION' ? 'bg-[#eef6fc] text-[#22638e]' : 'text-[#5f7386] hover:bg-[#f7fafc]'"
            data-testid="view-operation"
            type="button"
            @click="activeView = 'OPERATION'"
          >
            操作日志
          </button>
          <button
            class="h-7 rounded px-2.5 text-[9px]"
            :class="activeView === 'LOGIN' ? 'bg-[#eef6fc] text-[#22638e]' : 'text-[#5f7386] hover:bg-[#f7fafc]'"
            data-testid="view-login"
            type="button"
            @click="activeView = 'LOGIN'"
          >
            登录审计
          </button>
        </div>

        <div v-if="can('审计导出')" class="flex flex-wrap items-end gap-2">
          <label class="flex flex-col gap-1 text-[9px] text-[#5f7386]">
            报表类型
            <select v-model="exportType" class="h-7 rounded border border-[#d7e2ec] bg-white px-1.5 text-[9px] text-[#344d62] outline-none" data-testid="export-type">
              <option value="OPERATION">操作日志</option>
              <option value="LOGIN">登录审计</option>
            </select>
          </label>
          <label class="flex flex-col gap-1 text-[9px] text-[#5f7386]">
            时间范围（1~90 天）
            <input v-model.number="exportRange" class="h-7 w-[86px] rounded border border-[#d7e2ec] bg-white px-1.5 text-[9px] text-[#344d62] outline-none" data-testid="export-range" type="number" min="1" max="90" />
          </label>
          <button class="h-7 rounded border border-[#cfe0ec] bg-white px-3 text-[9px] text-[#2c6a91] hover:bg-[#f3f9fd] disabled:opacity-50" data-testid="export-submit" type="button" :disabled="exporting" @click="submitExport">
            {{ exporting ? '导出中…' : '导出报表' }}
          </button>
          <p
            v-if="exportFeedback"
            class="text-[9px]"
            :class="exportFeedback.type === 'error' ? 'text-[#a8382f]' : 'text-[#1a7d5b]'"
            data-testid="export-feedback"
            role="alert"
          >
            {{ exportFeedback.message }}
          </p>
        </div>
      </div>

      <p v-if="loadError" class="mx-4 mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="audit-error" role="alert">
        审计日志加载失败：{{ loadError.message }}
        <span v-if="loadError.traceId">（traceId：{{ loadError.traceId }}）</span>
      </p>

      <p v-if="loading" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">加载中…</p>

      <div v-if="!loading && !loadError && activeView === 'OPERATION'" class="overflow-x-auto">
        <table class="w-full min-w-[620px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="px-4 py-2.5 font-medium">操作账号</th>
              <th class="px-3 py-2.5 font-medium">操作时间</th>
              <th class="px-4 py-2.5 font-medium">操作内容</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <tr v-for="log in operationLogs" :key="log.id" class="hover:bg-[#fafcfe]">
              <td class="px-4 py-2.5">
                <div class="font-medium text-[#2c4a60]">{{ log.accountName ?? '—' }}</div>
                <div class="mt-0.5 text-[8px] text-[#94a2af]">
                  {{ log.employeeNo ?? '—' }}<span v-if="log.requestPath"> · {{ log.requestPath }}</span>
                </div>
              </td>
              <td class="num px-3 py-2.5 text-[9px] text-[#75899a]">{{ formatTime(log.operateTime) }}</td>
              <td class="px-4 py-2.5">
                <span class="mr-1.5 rounded-sm px-1.5 py-0.5 text-[8px]" :class="logCategory(log.operateContent).cls">
                  {{ logCategory(log.operateContent).label }}
                </span>
                {{ log.operateContent ?? '—' }}
                <div v-if="log.traceId" class="mt-0.5 text-[8px] text-[#94a2af]">链路ID {{ log.traceId }}</div>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="operationLogs.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">暂无操作日志</p>
      </div>

      <div v-if="!loading && !loadError && activeView === 'LOGIN'" class="overflow-x-auto">
        <table class="w-full min-w-[620px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="px-4 py-2.5 font-medium">操作账号</th>
              <th class="px-3 py-2.5 font-medium">登录结果</th>
              <th class="px-3 py-2.5 font-medium">登录时间</th>
              <th class="px-3 py-2.5 font-medium">客户端</th>
              <th class="px-4 py-2.5 font-medium">操作内容</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <tr v-for="record in loginRecords" :key="record.id" class="hover:bg-[#fafcfe]">
              <td class="px-4 py-2.5">
                <div class="font-medium text-[#2c4a60]">{{ record.accountName ?? '—' }}</div>
                <div class="mt-0.5 text-[8px] text-[#94a2af]">{{ record.employeeNo ?? '—' }}</div>
              </td>
              <td class="px-3 py-2.5">
                <span class="rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-1.5 py-0.5 text-[8px] text-[#177f59]">{{ record.loginResult ?? '—' }}</span>
              </td>
              <td class="num px-3 py-2.5 text-[9px] text-[#75899a]">{{ formatTime(record.operateTime) }}</td>
              <td class="px-3 py-2.5 text-[#637b8e]">{{ record.clientInfo ?? '—' }}</td>
              <td class="px-4 py-2.5">
                {{ record.operateContent ?? '—' }}
                <div v-if="record.traceId" class="mt-0.5 text-[8px] text-[#94a2af]">链路ID {{ record.traceId }}</div>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="loginRecords.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">暂无登录审计记录</p>
      </div>

      <div class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2.5 text-[8.5px] text-[#93a1af]">
        <span>
          共 {{ activeView === 'OPERATION' ? operationTotal : loginTotal }} 条记录 · 按操作时间倒序
        </span>
        <span class="flex items-center gap-2">
          <button
            class="rounded border border-[#d6e2ec] bg-white px-2 py-1 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
            type="button"
            data-testid="audit-prev"
            :disabled="activeView === 'OPERATION' ? operationPage <= 1 : loginPage <= 1"
            @click="changePage(-1)"
          >
            上一页
          </button>
          <span class="num" data-testid="audit-page-info">
            {{ activeView === 'OPERATION' ? operationPage : loginPage }} /
            {{ activeView === 'OPERATION' ? operationPages : loginPages }}
          </span>
          <button
            class="rounded border border-[#d6e2ec] bg-white px-2 py-1 text-[8.5px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
            type="button"
            data-testid="audit-next"
            :disabled="activeView === 'OPERATION' ? operationPage >= operationPages : loginPage >= loginPages"
            @click="changePage(1)"
          >
            下一页
          </button>
          <span class="flex items-center gap-1">
            <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
            日志不可编辑与删除
          </span>
        </span>
      </div>
    </div>
  </section>
</template>
