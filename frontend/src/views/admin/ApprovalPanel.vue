<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import {
  approveApproval,
  fetchApprovals,
  rejectApproval,
  type ApprovalStatus,
  type ApprovalVO
} from '../../api/approvals'
import { usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 关键操作复核功能区：待复核列表、通过/驳回；驳回原因必填，本人不可复核本人事项（服务端强校验）。
 * Implements: spec.md#REQ-74、AC-92；plan.md#3.2 /api/v1/admin/approvals。
 */

const PAGE_SIZE = 10

const { can } = usePermission()
const canReview = computed(() => can('关键操作复核'))

const STATUS_OPTIONS: Array<{ value: ApprovalStatus | ''; label: string }> = [
  { value: 'PENDING', label: '待复核' },
  { value: 'APPROVED', label: '已复核' },
  { value: 'REJECTED', label: '已驳回' },
  { value: '', label: '全部' }
]

const activeStatus = ref<ApprovalStatus | ''>('PENDING')
const page = ref(1)
const records = ref<ApprovalVO[]>([])
const total = ref(0)
const loading = ref(false)
const message = ref('')
const error = ref('')

const reviewingId = ref<number | null>(null)
const rejectTarget = ref<ApprovalVO | null>(null)
const rejectComment = ref('')
const rejectError = ref('')
const rejectSubmitting = ref(false)

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))

onMounted(() => {
  if (canReview.value) {
    void load()
  }
})

watch(activeStatus, () => {
  page.value = 1
  void load()
})

async function load(): Promise<void> {
  if (!canReview.value) {
    return
  }
  loading.value = true
  error.value = ''
  try {
    const result = await fetchApprovals(activeStatus.value, page.value, PAGE_SIZE)
    records.value = result.records
    total.value = result.total
  } catch (cause) {
    records.value = []
    total.value = 0
    error.value = toMessage(cause)
  } finally {
    loading.value = false
  }
}

async function changePage(delta: number): Promise<void> {
  const next = page.value + delta
  if (next < 1 || next > pageCount.value) {
    return
  }
  page.value = next
  await load()
}

async function approve(item: ApprovalVO): Promise<void> {
  reviewingId.value = item.approvalId
  message.value = ''
  error.value = ''
  try {
    await approveApproval(item.approvalId)
    message.value = `复核单 ${item.approvalId} 已复核通过`
    await load()
  } catch (cause) {
    error.value = toMessage(cause)
  } finally {
    reviewingId.value = null
  }
}

function openReject(item: ApprovalVO): void {
  rejectTarget.value = item
  rejectComment.value = ''
  rejectError.value = ''
}

function closeReject(): void {
  if (rejectSubmitting.value) {
    return
  }
  rejectTarget.value = null
  rejectComment.value = ''
  rejectError.value = ''
}

async function submitReject(): Promise<void> {
  const target = rejectTarget.value
  if (!target) {
    return
  }
  const reason = rejectComment.value.trim()
  if (!reason) {
    rejectError.value = '请填写驳回原因'
    return
  }
  rejectSubmitting.value = true
  rejectError.value = ''
  try {
    await rejectApproval(target.approvalId, reason)
    message.value = `复核单 ${target.approvalId} 已驳回`
    rejectTarget.value = null
    await load()
  } catch (cause) {
    rejectError.value = toMessage(cause)
  } finally {
    rejectSubmitting.value = false
  }
}

function toMessage(cause: unknown): string {
  return cause instanceof ApiError ? cause.message : '操作失败，请稍后重试'
}

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 19) : '—'
}
</script>

<template>
  <section v-if="canReview" class="approval-panel" data-testid="approval-panel">
    <header class="panel-header">
      <h3>关键操作复核</h3>
      <span class="hint">账号停用、密码重置、角色权限、模型 Key 与参数配置需复核后生效；本人不可复核本人事项（AC-92）</span>
    </header>

    <nav class="status-tabs">
      <button
        v-for="option in STATUS_OPTIONS"
        :key="option.value || 'ALL'"
        type="button"
        :class="{ active: activeStatus === option.value }"
        :data-testid="`approval-filter-${option.value || 'ALL'}`"
        @click="activeStatus = option.value"
      >
        {{ option.label }}
      </button>
    </nav>

    <p v-if="message" class="panel-message" data-testid="approval-message">{{ message }}</p>
    <p v-if="error" class="panel-error" data-testid="approval-error">{{ error }}</p>
    <p v-if="loading" class="empty-state">加载中…</p>

    <table v-else-if="records.length" class="approval-table" data-testid="approval-table">
      <thead>
        <tr>
          <th>复核单号</th>
          <th>操作类型</th>
          <th>提交人</th>
          <th>提交时间</th>
          <th>状态</th>
          <th>复核意见</th>
          <th>操作</th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="item in records" :key="item.approvalId" :data-testid="`approval-row-${item.approvalId}`">
          <td>{{ item.approvalId }}</td>
          <td>{{ item.operationTypeName ?? item.operationType }}</td>
          <td>{{ item.submitterId ?? '—' }}</td>
          <td>{{ formatTime(item.createdAt) }}</td>
          <td>{{ item.statusName ?? item.status }}</td>
          <td class="comment">{{ item.reviewComment || '—' }}</td>
          <td class="actions">
            <template v-if="item.status === 'PENDING'">
              <button
                type="button"
                :disabled="reviewingId === item.approvalId"
                :data-testid="`approval-approve-${item.approvalId}`"
                @click="approve(item)"
              >
                通过
              </button>
              <button
                type="button"
                class="danger"
                :data-testid="`approval-reject-${item.approvalId}`"
                @click="openReject(item)"
              >
                驳回
              </button>
            </template>
            <span v-else class="readonly">已处理</span>
          </td>
        </tr>
      </tbody>
    </table>
    <p v-else class="empty-state" data-testid="approval-empty">
      {{ activeStatus === 'PENDING' ? '当前没有待复核事项' : '暂无复核记录' }}
    </p>

    <footer v-if="total > PAGE_SIZE" class="pager">
      <button type="button" :disabled="page <= 1" @click="changePage(-1)">上一页</button>
      <span data-testid="approval-page-text">第 {{ page }} / {{ pageCount }} 页 · 共 {{ total }} 条</span>
      <button type="button" :disabled="page >= pageCount" @click="changePage(1)">下一页</button>
    </footer>

    <div
      v-if="rejectTarget"
      class="dialog-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="驳回复核事项"
      data-testid="approval-reject-dialog"
    >
      <div class="dialog">
        <h4>驳回复核单 {{ rejectTarget.approvalId }}</h4>
        <label>
          驳回原因
          <textarea
            v-model="rejectComment"
            data-testid="approval-reject-comment"
            aria-label="驳回原因"
            rows="3"
            placeholder="必填，随复核结论记入操作日志"
          />
        </label>
        <p v-if="rejectError" class="panel-error" data-testid="approval-reject-error">{{ rejectError }}</p>
        <div class="dialog-actions">
          <button type="button" :disabled="rejectSubmitting" @click="closeReject">取消</button>
          <button
            type="button"
            class="danger"
            :disabled="rejectSubmitting"
            data-testid="approval-reject-submit"
            @click="submitReject"
          >
            确认驳回
          </button>
        </div>
      </div>
    </div>
  </section>
</template>

<style scoped>
.approval-panel {
  padding: 0;
  border: none;
}

.panel-header {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
}

.hint {
  color: #6b7280;
  font-size: 12px;
}

.status-tabs {
  display: flex;
  gap: 6px;
  margin-top: 12px;
}

.status-tabs button {
  padding: 6px 12px;
  border: 1px solid #e5e7eb;
  border-radius: 6px;
  background: #ffffff;
  color: #4b5563;
  cursor: pointer;
}

.status-tabs button.active {
  border-color: #2563eb;
  color: #2563eb;
}

.approval-table {
  width: 100%;
  margin-top: 12px;
  border-collapse: collapse;
  font-size: 14px;
}

.approval-table th,
.approval-table td {
  padding: 8px;
  border-bottom: 1px solid #e5e7eb;
  text-align: left;
  vertical-align: top;
}

.comment {
  max-width: 220px;
  word-break: break-word;
}

.actions {
  white-space: nowrap;
}

.actions button {
  margin-right: 6px;
  padding: 4px 10px;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  background: #ffffff;
  cursor: pointer;
}

.actions button.danger {
  border-color: #fca5a5;
  color: #b91c1c;
}

.readonly {
  color: #9ca3af;
  font-size: 12px;
}

.panel-message {
  margin-top: 10px;
  color: #047857;
}

.panel-error {
  margin-top: 10px;
  color: #b91c1c;
}

.empty-state {
  margin-top: 12px;
  color: #6b7280;
  font-size: 14px;
}

.pager {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 10px;
  margin-top: 12px;
  font-size: 13px;
  color: #4b5563;
}

.dialog-backdrop {
  position: fixed;
  inset: 0;
  z-index: 30;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(15, 23, 42, 0.35);
}

.dialog {
  width: 420px;
  max-width: calc(100vw - 32px);
  padding: 18px;
  border-radius: 10px;
  background: #ffffff;
}

.dialog h4 {
  margin: 0 0 12px;
}

.dialog label {
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 13px;
  color: #374151;
}

.dialog textarea {
  padding: 8px;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  font: inherit;
  resize: vertical;
}

.dialog-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 14px;
}

.dialog-actions button {
  padding: 6px 14px;
  border: 1px solid #d1d5db;
  border-radius: 6px;
  background: #ffffff;
  cursor: pointer;
}

.dialog-actions button.danger {
  border-color: #fca5a5;
  color: #b91c1c;
}
</style>
