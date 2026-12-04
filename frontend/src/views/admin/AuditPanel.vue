<script setup lang="ts">
import { ref } from 'vue'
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

const expanded = ref(false)
const activeView = ref<'OPERATION' | 'LOGIN'>('OPERATION')
const operationLogs = ref<AuditLogVO[]>([])
const loginRecords = ref<LoginRecordVO[]>([])
const loading = ref(false)
const loadError = ref<AsyncErrorState | null>(null)

const exportType = ref<AuditReportType>('OPERATION')
const exportRange = ref(90)
const exporting = ref(false)
const exportFeedback = ref<{ type: 'success' | 'error'; message: string } | null>(null)

async function loadLogs(): Promise<void> {
  loading.value = true
  loadError.value = null
  try {
    const [operationPage, loginPage] = await Promise.all([
      fetchOperationLogs(undefined, 1, 10),
      fetchLoginRecords(undefined, 1, 10)
    ])
    operationLogs.value = operationPage.records
    loginRecords.value = loginPage.records
  } catch (cause) {
    loadError.value = toAsyncError(cause)
  } finally {
    loading.value = false
  }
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
</script>

<template>
  <section class="audit-panel">
    <header class="audit-panel__header">
      <button class="btn btn--toggle" data-testid="audit-toggle" type="button" @click="toggle">
        审计日志{{ expanded ? '（收起）' : '' }}
      </button>
      <p class="audit-panel__note">审计日志只读，不可编辑或删除；仅保留最近 90 天。</p>
    </header>

    <div v-if="expanded" class="audit-content" data-testid="audit-content">
      <div class="audit-views">
        <button
          class="btn btn--small"
          :class="{ 'btn--active': activeView === 'OPERATION' }"
          data-testid="view-operation"
          type="button"
          @click="activeView = 'OPERATION'"
        >
          操作日志
        </button>
        <button
          class="btn btn--small"
          :class="{ 'btn--active': activeView === 'LOGIN' }"
          data-testid="view-login"
          type="button"
          @click="activeView = 'LOGIN'"
        >
          登录审计
        </button>
      </div>

      <div v-if="can('审计导出')" class="audit-export">
        <label class="export-field">
          <span>报表类型</span>
          <select v-model="exportType" data-testid="export-type">
            <option value="OPERATION">操作日志</option>
            <option value="LOGIN">登录审计</option>
          </select>
        </label>
        <label class="export-field">
          <span>时间范围（1~90 天）</span>
          <input v-model.number="exportRange" data-testid="export-range" type="number" min="1" max="90" />
        </label>
        <button class="btn btn--primary" data-testid="export-submit" type="button" :disabled="exporting" @click="submitExport">
          {{ exporting ? '导出中…' : '导出报表' }}
        </button>
        <p
          v-if="exportFeedback"
          class="audit-export__feedback"
          :class="exportFeedback.type === 'error' ? 'audit-export__feedback--error' : ''"
          data-testid="export-feedback"
          role="alert"
        >
          {{ exportFeedback.message }}
        </p>
      </div>

      <p v-if="loadError" class="audit-panel__error" data-testid="audit-error" role="alert">
        审计日志加载失败：{{ loadError.message }}
        <span v-if="loadError.traceId">（traceId：{{ loadError.traceId }}）</span>
      </p>

      <p v-if="loading" class="audit-panel__hint">加载中…</p>

      <div v-if="!loading && !loadError && activeView === 'OPERATION'" class="audit-table-wrapper">
        <table class="audit-table">
          <thead>
            <tr>
              <th>账号</th>
              <th>工号</th>
              <th>操作时间</th>
              <th>操作内容</th>
              <th>请求路径</th>
              <th>链路ID</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="log in operationLogs" :key="log.id">
              <td>{{ log.accountName ?? '—' }}</td>
              <td>{{ log.employeeNo ?? '—' }}</td>
              <td>{{ formatTime(log.operateTime) }}</td>
              <td>{{ log.operateContent ?? '—' }}</td>
              <td>{{ log.requestPath ?? '—' }}</td>
              <td>{{ log.traceId ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
        <p v-if="operationLogs.length === 0" class="audit-panel__hint">暂无操作日志</p>
      </div>

      <div v-if="!loading && !loadError && activeView === 'LOGIN'" class="audit-table-wrapper">
        <table class="audit-table">
          <thead>
            <tr>
              <th>账号</th>
              <th>工号</th>
              <th>登录结果</th>
              <th>登录时间</th>
              <th>客户端</th>
              <th>操作内容</th>
              <th>链路ID</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="record in loginRecords" :key="record.id">
              <td>{{ record.accountName ?? '—' }}</td>
              <td>{{ record.employeeNo ?? '—' }}</td>
              <td>{{ record.loginResult ?? '—' }}</td>
              <td>{{ formatTime(record.operateTime) }}</td>
              <td>{{ record.clientInfo ?? '—' }}</td>
              <td>{{ record.operateContent ?? '—' }}</td>
              <td>{{ record.traceId ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
        <p v-if="loginRecords.length === 0" class="audit-panel__hint">暂无登录审计记录</p>
      </div>
    </div>
  </section>
</template>

<style scoped>
.audit-panel {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.audit-panel__header {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
}

.btn {
  padding: 6px 12px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: transparent;
  color: var(--color-text, #e6edf7);
  cursor: pointer;
}

.btn--toggle {
  border-color: var(--color-accent, #4da3ff);
  color: var(--color-accent, #4da3ff);
}

.btn--small {
  padding: 4px 10px;
  font-size: 12px;
}

.btn--active {
  background: rgba(77, 163, 255, 0.18);
  border-color: var(--color-accent, #4da3ff);
  color: var(--color-accent, #4da3ff);
}

.btn--primary {
  border-color: var(--color-accent, #4da3ff);
  background: var(--color-accent, #4da3ff);
  color: #04101f;
  font-weight: 600;
}

.audit-panel__note {
  margin: 0;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.audit-content {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 16px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 8px;
  background: rgba(16, 26, 46, 0.75);
}

.audit-views {
  display: flex;
  gap: 8px;
}

.audit-export {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  gap: 12px;
  padding: 12px;
  border: 1px dashed var(--color-border, #1e2c47);
  border-radius: 6px;
}

.export-field {
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 12px;
  color: var(--color-text-muted, #a9b7cc);
}

.export-field select,
.export-field input {
  padding: 6px 8px;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
  background: var(--color-bg, #0b1220);
  color: var(--color-text, #e6edf7);
}

.audit-export__feedback {
  margin: 0;
  font-size: 12px;
  color: var(--color-accent, #4da3ff);
}

.audit-export__feedback--error {
  color: #ff8f8f;
}

.audit-panel__error {
  margin: 0;
  padding: 10px 12px;
  border-radius: 6px;
  background: rgba(255, 107, 107, 0.12);
  color: #ff8f8f;
  font-size: 13px;
}

.audit-panel__hint {
  margin: 0;
  padding: 12px;
  color: var(--color-text-muted, #a9b7cc);
  text-align: center;
  font-size: 13px;
}

.audit-table-wrapper {
  overflow-x: auto;
  border: 1px solid var(--color-border, #1e2c47);
  border-radius: 6px;
}

.audit-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}

.audit-table th,
.audit-table td {
  padding: 9px 10px;
  border-bottom: 1px solid var(--color-border, #1e2c47);
  text-align: left;
  white-space: nowrap;
}

.audit-table th {
  color: var(--color-text-muted, #a9b7cc);
  font-weight: 500;
}
</style>
