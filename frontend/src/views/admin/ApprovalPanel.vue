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
 * 视觉对齐 prototype.html `data-page="review"`：三张统计卡 + 待复核事项列表 + 复核记录。
 * Implements: spec.md#REQ-74、AC-92；plan.md#3.2 /api/v1/admin/approvals。
 */

const PAGE_SIZE = 10

const { can } = usePermission()
const canReview = computed(() => can('关键操作复核'))

const STATUS_OPTIONS: Array<{ value: ApprovalStatus | ''; label: string }> = [
  { value: 'PENDING', label: '待复核' },
  { value: '', label: '全部' }
]

const activeStatus = ref<ApprovalStatus | ''>('PENDING')
const page = ref(1)
const records = ref<ApprovalVO[]>([])
const total = ref(0)
const pendingTotal = ref(0)
const approvedTotal = ref(0)
const rejectedTotal = ref(0)
const loading = ref(false)
const message = ref('')
const error = ref('')

const reviewingId = ref<number | null>(null)
const rejectTarget = ref<ApprovalVO | null>(null)
const rejectComment = ref('')
const rejectError = ref('')
const rejectSubmitting = ref(false)

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / PAGE_SIZE)))
const historyRecords = computed(() =>
  records.value.filter((item) => item.status !== 'PENDING').slice(0, 5)
)

onMounted(() => {
  if (canReview.value) {
    void load()
    void loadCounts()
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

/** 统计卡数据：待复核 / 累计通过 / 累计驳回（只读计数，不改变复核流程）。 */
async function loadCounts(): Promise<void> {
  try {
    const [pending, approved, rejected] = await Promise.all([
      fetchApprovals('PENDING', 1, 1),
      fetchApprovals('APPROVED', 1, 1),
      fetchApprovals('REJECTED', 1, 1)
    ])
    pendingTotal.value = pending.total
    approvedTotal.value = approved.total
    rejectedTotal.value = rejected.total
  } catch {
    pendingTotal.value = 0
    approvedTotal.value = 0
    rejectedTotal.value = 0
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
    await loadCounts()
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
    await loadCounts()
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
    <section class="grid grid-cols-2 gap-3.5 xl:grid-cols-3">
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">待复核</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="approval-stat-pending">{{ pendingTotal }}</div>
        <div class="mt-1 text-[10px] text-[#9b8a72]">仅本人以外事项可复核</div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">累计通过</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="approval-stat-approved">{{ approvedTotal }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">仅具复核权限角色可操作</div>
      </div>
      <div class="rounded-md border border-[#dce5ef] bg-white p-4">
        <div class="text-[11px] text-[#677b8f]">累计驳回</div>
        <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="approval-stat-rejected">{{ rejectedTotal }}</div>
        <div class="mt-1 text-[10px] text-[#8c9ba9]">驳回需填写原因并写入日志</div>
      </div>
    </section>

    <p v-if="message" class="mt-3 rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-3 py-2 text-[10px] text-[#177f59]" data-testid="approval-message">{{ message }}</p>
    <p v-if="error" class="mt-3 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[10px] text-[#b91c1c]" data-testid="approval-error">{{ error }}</p>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8">
        <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
          <h3 class="text-[13px] font-semibold text-[#17344f]">待复核事项</h3>
          <div class="flex gap-1">
            <button
              v-for="option in STATUS_OPTIONS"
              :key="option.value || 'ALL'"
              class="rounded px-2.5 py-1 text-[9px]"
              :class="activeStatus === option.value
                ? 'bg-[#0f5b95] font-medium text-white'
                : 'text-[#607487] hover:bg-[#eef4f9]'"
              type="button"
              :data-testid="`approval-filter-${option.value || 'ALL'}`"
              @click="activeStatus = option.value"
            >
              {{ option.label }}
            </button>
          </div>
        </div>

        <p v-if="loading" class="p-4 text-[10px] text-[#8a99a7]">加载中…</p>
        <div v-else-if="records.length" class="space-y-2 p-4" data-testid="approval-table">
          <article
            v-for="item in records"
            :key="item.approvalId"
            class="rounded-sm border border-[#e1eaf2] bg-[#f9fbfd] p-3"
            :data-testid="`approval-row-${item.approvalId}`"
          >
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div class="flex flex-wrap items-center gap-2 text-[10px]">
                <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#2c6288]">
                  {{ item.operationTypeName ?? item.operationType }}
                </span>
                <span class="font-medium text-[#2c4a60]">复核单 {{ item.approvalId }}</span>
                <span class="num text-[9px] text-[#93a1ae]">{{ formatTime(item.createdAt) }}</span>
              </div>
              <span
                class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                :class="item.status === 'PENDING'
                  ? 'border-[#f0dcb8] bg-[#fffaf1] text-[#9c6a22]'
                  : item.status === 'APPROVED'
                    ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                    : 'border-[#f0c8bf] bg-[#fff4f1] text-[#ab4d35]'"
              >
                {{ item.statusName ?? item.status }}
              </span>
            </div>
            <div class="mt-1.5 text-[9px] text-[#718596]">
              提交人 {{ item.submitterId ?? '—' }} · 复核意见 {{ item.reviewComment || '—' }}
            </div>
            <div v-if="item.status === 'PENDING'" class="mt-2 flex justify-end gap-1.5">
              <button
                class="rounded bg-[#0f5b95] px-2.5 py-1 text-[9px] font-medium text-white hover:bg-[#0b4b7c] disabled:opacity-60"
                type="button"
                :disabled="reviewingId === item.approvalId"
                :data-testid="`approval-approve-${item.approvalId}`"
                @click="approve(item)"
              >
                通过
              </button>
              <button
                class="rounded border border-[#f0c8bf] bg-[#fff4f1] px-2.5 py-1 text-[9px] text-[#ab4d35] hover:bg-[#fdece8]"
                type="button"
                :data-testid="`approval-reject-${item.approvalId}`"
                @click="openReject(item)"
              >
                驳回
              </button>
            </div>
          </article>
        </div>
        <p v-else class="p-4 text-[10px] text-[#8a99a7]" data-testid="approval-empty">
          {{ activeStatus === 'PENDING' ? '当前没有待复核事项。' : '暂无复核记录。' }}
        </p>

        <div v-if="total > PAGE_SIZE" class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
          <button class="text-[#236a9b] hover:underline disabled:text-[#c4ced7]" type="button" :disabled="page <= 1" @click="changePage(-1)">上一页</button>
          <span data-testid="approval-page-text">第 {{ page }} / {{ pageCount }} 页 · 共 {{ total }} 条</span>
          <button class="text-[#236a9b] hover:underline disabled:text-[#c4ced7]" type="button" :disabled="page >= pageCount" @click="changePage(1)">下一页</button>
        </div>
      </article>

      <aside class="col-span-12 space-y-4 xl:col-span-4">
        <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">复核记录</h3>
          </div>
          <div v-if="historyRecords.length" class="mt-3 space-y-2">
            <div v-for="item in historyRecords" :key="`history-${item.approvalId}`" class="flex items-start justify-between gap-2 text-[9px]">
              <div class="min-w-0">
                <div class="truncate text-[#4b6478]">复核单 {{ item.approvalId }} · {{ item.operationTypeName ?? item.operationType }}</div>
                <div class="mt-0.5 text-[#93a1ae]">{{ formatTime(item.createdAt) }} · {{ item.submitterId ?? '—' }}</div>
              </div>
              <span class="shrink-0 text-[#718596]">{{ item.statusName ?? item.status }}</span>
            </div>
          </div>
          <p v-else class="mt-3 text-[9px] text-[#93a1af]">暂无复核记录。</p>
        </article>

        <article class="rounded-md border border-[#f0dcb8] bg-[#fffaf1] p-4 text-[9px] leading-4 text-[#8a6a2c]">
          复核规则：账号停用、密码重置、角色权限、模型 Key 与参数配置需复核后生效；提交人与复核人须为不同角色，本人不可复核本人事项，复核结论写入审计日志。
        </article>
      </aside>
    </section>

    <div
      v-if="rejectTarget"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      role="dialog"
      aria-modal="true"
      aria-label="驳回复核事项"
      data-testid="approval-reject-dialog"
    >
      <div class="w-full max-w-[520px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">驳回复核单 {{ rejectTarget.approvalId }}</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">驳回需填写原因，原因将写入复核记录与审计日志</p>
          </div>
          <button class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]" type="button" @click="closeReject">
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <div class="p-5">
          <label class="text-[10px] font-medium text-[#536b7e]">驳回原因</label>
          <textarea
            v-model="rejectComment"
            class="mt-1.5 w-full rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
            data-testid="approval-reject-comment"
            aria-label="驳回原因"
            rows="3"
            placeholder="例如：权限范围与岗位职责不匹配，请补充说明后重新提交"
          />
          <p v-if="rejectError" class="mt-1.5 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="approval-reject-error">{{ rejectError }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]" type="button" :disabled="rejectSubmitting" @click="closeReject">取消</button>
            <button
              class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
              type="button"
              :disabled="rejectSubmitting"
              data-testid="approval-reject-submit"
              @click="submitReject"
            >
              确认驳回
            </button>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>
