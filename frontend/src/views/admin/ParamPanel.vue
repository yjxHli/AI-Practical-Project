<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { fetchParams, submitParamUpdate, type ParamVO } from '../../api/params'
import { fetchApprovals, type ApprovalVO } from '../../api/approvals'
import { usePermission } from '../../composables/usePermission'
import { ApiError } from '../../types/api'

/**
 * 参数配置功能区：读取 Nacos 当前值；变更先提交复核单，通过后发布 Nacos 即时生效（不建 sys_param）。
 * 视觉对齐 prototype.html `data-page="params"`：两列「标签在上 + 输入框」表单 + 底部当前生效与提交按钮 + 变更记录表。
 * Implements: spec.md#REQ-63、REQ-74、AC-75、AC-92；plan.md#3.2 /api/v1/admin/params、#1.4 AD-17。
 */

const { can } = usePermission()
const canConfig = computed(() => can('参数配置'))

const params = ref<ParamVO[]>([])
const original = ref<Record<string, string>>({})
const drafts = ref<Record<string, string>>({})
const message = ref('')
const submitting = ref(false)

interface ParamHistoryRow {
  id: number
  time: string
  paramKey: string
  change: string
  reviewer: string
}

const historyRows = ref<ParamHistoryRow[]>([])
const historyError = ref('')

onMounted(() => {
  if (canConfig.value) {
    void loadParams()
    void loadHistory()
  }
})

function formatTime(value: string | null): string {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function reviewerLabel(item: ApprovalVO): string {
  const reviewer = item.reviewerId ? `账号#${item.reviewerId}` : '—'
  if (item.status === 'APPROVED') {
    return reviewer
  }
  if (item.status === 'REJECTED') {
    return `${reviewer}（已驳回）`
  }
  return '待复核'
}

/** 参数变更记录：读取真实复核单（operationType=PARAM_CONFIG），不再使用固定示例。 */
async function loadHistory(): Promise<void> {
  try {
    const page = await fetchApprovals('', 1, 50)
    historyRows.value = page.records
      .filter((item) => item.operationType === 'PARAM_CONFIG')
      .map((item) => {
        let paramKey = item.operationTypeName ?? item.operationType
        let change = item.reviewComment ?? '—'
        if (item.payload) {
          try {
            const payload = JSON.parse(item.payload) as { key?: string; value?: string }
            paramKey = payload.key ?? paramKey
            change = payload.value !== undefined ? `调整为 ${payload.value}` : change
          } catch {
            change = item.payload
          }
        }
        return {
          id: item.approvalId,
          time: formatTime(item.createdAt),
          paramKey,
          change,
          reviewer: reviewerLabel(item)
        }
      })
  } catch (error) {
    historyError.value = toMessage(error)
  }
}

async function loadParams(): Promise<void> {
  try {
    params.value = await fetchParams()
    original.value = Object.fromEntries(params.value.map((param) => [param.key, param.value]))
    drafts.value = { ...original.value }
  } catch (error) {
    message.value = toMessage(error)
  }
}

/** 当前生效值摘要：与原型「当前生效：2026 Q3 · 0.75 · 500MB · 90 天」同一形态。 */
const appliedSummary = computed(() =>
  params.value.map((param) => `${original.value[param.key] ?? param.value}`).join(' · ')
)

const dirtyParams = computed(() =>
  params.value.filter((param) => (drafts.value[param.key] ?? '').trim() !== (original.value[param.key] ?? ''))
)

async function submitAll(): Promise<void> {
  if (submitting.value) {
    return
  }
  const empty = params.value.find((param) => !(drafts.value[param.key] ?? '').trim())
  if (empty) {
    message.value = '参数值不能为空'
    return
  }
  const changed = dirtyParams.value
  if (changed.length === 0) {
    message.value = '参数未发生变更，无需提交复核'
    return
  }
  submitting.value = true
  try {
    const ids: string[] = []
    for (const param of changed) {
      const submitted = await submitParamUpdate(param.key, { value: (drafts.value[param.key] ?? '').trim() })
      ids.push(String(submitted.approvalId))
    }
    message.value = `已提交复核，复核单编号 ${ids.join('、')}（通过后生效）`
    await loadHistory()
  } catch (error) {
    message.value = toMessage(error)
  } finally {
    submitting.value = false
  }
}

function toMessage(error: unknown): string {
  return error instanceof ApiError ? error.message : '操作失败，请稍后重试'
}
</script>

<template>
  <section v-if="canConfig" class="param-panel" data-testid="params-panel">
    <article class="mt-4 rounded-md border border-[#dbe5ef] bg-white p-4">
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">运行参数</h3>
      </div>

      <form class="mt-3 grid grid-cols-2 gap-3" @submit.prevent="submitAll">
        <div v-for="param in params" :key="param.key" :data-testid="`param-row-${param.key}`">
          <label class="text-[10px] font-medium text-[#536b7e]" :for="`param-${param.key}`">{{ param.description }}</label>
          <input
            :id="`param-${param.key}`"
            v-model="drafts[param.key]"
            class="mt-1 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none focus:border-[#4b8fbf]"
            :data-testid="`param-input-${param.key}`"
            :aria-label="`${param.description}新值`"
          />
        </div>

        <p
          v-if="message"
          class="col-span-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]"
          data-testid="params-message"
          role="alert"
        >
          {{ message }}
        </p>

        <div class="col-span-2 flex items-center justify-between">
          <span class="text-[9px] text-[#8a99a7]" data-testid="params-applied">
            当前生效：{{ appliedSummary }}
          </span>
          <button
            class="h-8 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
            type="submit"
            :disabled="submitting"
            data-testid="params-submit"
          >
            提交参数变更
          </button>
        </div>
      </form>
    </article>

    <article class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white">
      <div class="border-b border-[#edf2f7] px-4 py-3">
        <h3 class="text-[13px] font-semibold text-[#17344f]">变更记录</h3>
      </div>
      <table class="w-full border-collapse text-left">
        <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
          <tr>
            <th class="px-4 py-2.5 font-medium">时间</th>
            <th class="px-3 py-2.5 font-medium">参数</th>
            <th class="px-3 py-2.5 font-medium">变更内容</th>
            <th class="px-4 py-2.5 font-medium">复核人</th>
          </tr>
        </thead>
        <tbody class="divide-y divide-[#edf2f6] text-[10px] text-[#455b6f]">
          <tr v-for="row in historyRows" :key="row.id">
            <td class="px-4 py-2.5">{{ row.time }}</td>
            <td class="px-3 py-2.5">{{ row.paramKey }}</td>
            <td class="px-3 py-2.5">{{ row.change }}</td>
            <td class="px-4 py-2.5">{{ row.reviewer }}</td>
          </tr>
          <tr v-if="historyRows.length === 0">
            <td class="px-4 py-6 text-center text-[#93a1af]" colspan="4" data-testid="params-history-empty">{{ historyError || '暂无变更记录' }}</td>
          </tr>
        </tbody>
      </table>
    </article>
  </section>
</template>
