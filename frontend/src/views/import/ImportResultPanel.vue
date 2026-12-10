<template>
  <section data-testid="result-panel">
    <p class="text-[9px] text-[#93a1af]" data-testid="result-scope">数据口径：本次导入批次</p>

    <p v-if="errorMessage" class="mt-2 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-2.5 py-1.5 text-[9px] text-[#a8382f]" data-testid="result-error">{{ errorMessage }}</p>

    <p v-if="refreshHint" class="mt-2 rounded-sm border border-[#f0ddb8] bg-[#fffaf3] px-2.5 py-1.5 text-[9px] text-[#96661e]" data-testid="result-refresh-hint">{{ refreshHint }}</p>

    <div v-if="result" class="mt-3">
      <div class="grid grid-cols-2 gap-2.5 xl:grid-cols-4">
        <div class="rounded-sm border border-[#e3ecf3] bg-[#f9fbfd] p-3">
          <div class="text-[8.5px] text-[#8393a1]">总记录数</div>
          <div class="num mt-1 text-[16px] font-semibold text-[#25445d]" data-testid="stat-total">{{ result.totalRecords }}</div>
        </div>
        <div class="rounded-sm border border-[#e3ecf3] bg-[#f9fbfd] p-3">
          <div class="text-[8.5px] text-[#8393a1]">有效记录</div>
          <div class="num mt-1 text-[16px] font-semibold text-[#16815b]" data-testid="stat-valid">{{ result.validRecords }}</div>
        </div>
        <div class="rounded-sm border border-[#e3ecf3] bg-[#f9fbfd] p-3">
          <div class="text-[8.5px] text-[#8393a1]">重复记录</div>
          <div class="num mt-1 text-[16px] font-semibold text-[#9b6a2b]" data-testid="stat-duplicate">{{ result.duplicateRecords }}</div>
        </div>
        <div class="rounded-sm border border-[#e3ecf3] bg-[#f9fbfd] p-3">
          <div class="text-[8.5px] text-[#8393a1]">字段缺失</div>
          <div class="num mt-1 text-[16px] font-semibold text-[#9b6a2b]" data-testid="stat-missing">{{ result.missingFieldRecords }}</div>
        </div>
      </div>

      <div class="mt-3 grid grid-cols-1 gap-3 xl:grid-cols-[1fr_250px]">
        <div class="overflow-x-auto rounded border border-[#e3ebf3]">
          <table class="w-full min-w-[540px] border-collapse text-left">
            <thead class="bg-[#f6f9fb] text-[8.5px] text-[#718396]">
              <tr>
                <th class="px-2.5 py-2 font-medium">岗位名称</th>
                <th class="px-2.5 py-2 font-medium">城市</th>
                <th class="px-2.5 py-2 font-medium">月薪</th>
                <th class="px-2.5 py-2 font-medium">技能</th>
                <th class="px-2.5 py-2 font-medium">校验</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[8.5px] text-[#485f72]">
              <tr
                v-for="(job, index) in result.jobPage.records"
                :key="index"
                :class="job.validated ? '' : 'bg-[#fffaf3]'"
                :data-testid="`job-row-${index}`"
              >
                <td class="px-2.5 py-2">{{ job.jobName }}</td>
                <td class="px-2.5 py-2">{{ job.city }}</td>
                <td class="num px-2.5 py-2">{{ job.salary }}</td>
                <td class="px-2.5 py-2 text-[#6e8293]">{{ job.rawTags.join(' / ') }}</td>
                <td class="px-2.5 py-2">
                  <span :class="job.validated ? 'text-[#1a7d5b]' : 'text-[#a36a22]'">{{ job.validated ? '通过' : '待复核' }}</span>
                </td>
              </tr>
            </tbody>
          </table>
          <p v-if="result.jobPage.records.length === 0" class="py-5 text-center text-[9px] text-[#93a1af]" data-testid="job-empty">本批次暂无岗位记录</p>
        </div>

        <div class="space-y-2">
          <div class="rounded-sm border border-[#d4e7dd] bg-[#f7fcf9] p-2.5">
            <div class="flex items-center justify-between text-[8.5px]">
              <span class="text-[#316b56]">必填字段完整率</span>
              <span class="num font-medium text-[#1a7d5b]" data-testid="quality-required">{{ requiredCompleteText }}</span>
            </div>
            <div class="mt-1 h-1 overflow-hidden rounded-full bg-[#dfede7]">
              <div class="h-full rounded-full bg-[#2b8d6e]" :style="{ width: `${requiredRatePercent}%` }"></div>
            </div>
          </div>
          <div class="rounded-sm border border-[#dce6ef] bg-[#f9fbfd] p-2.5">
            <div class="flex items-center justify-between text-[8.5px]">
              <span class="text-[#3b5b72]">重复职位识别</span>
              <span class="num text-[#5f7689]" data-testid="quality-duplicates">{{ result.quality.duplicateJobCount }} 条</span>
            </div>
            <div class="mt-0.5 text-[7.5px] text-[#8b9aa8]">已按职位指纹自动去重</div>
          </div>
          <div class="rounded-sm border border-[#f0ddb8] bg-[#fffaf3] p-2.5">
            <div class="flex items-center justify-between text-[8.5px]">
              <span class="text-[#775b2f]">异常薪资范围</span>
              <span class="num text-[#96661e]" data-testid="quality-abnormal-salary">{{ result.quality.abnormalSalaryCount }} 条</span>
            </div>
            <div class="mt-0.5 text-[7.5px] text-[#9b8a72]">标记后不参与薪酬统计</div>
          </div>
          <div class="rounded-sm border border-[#dce6ef] bg-[#f9fbfd] p-2.5">
            <div class="flex items-center justify-between text-[8.5px]">
              <span class="text-[#3b5b72]">技能标签归一化</span>
              <span class="num text-[#5f7689]" data-testid="quality-tag-normalization">{{ tagNormalizationText }}</span>
            </div>
            <div class="mt-0.5 text-[7.5px] text-[#8b9aa8]">匹配系统技能标签字典</div>
          </div>
        </div>
      </div>

      <div class="mt-3 flex items-center justify-end gap-2">
        <button
          class="h-7 rounded border border-[#d6e2ec] bg-white px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="job-prev-page"
          :disabled="page <= 1"
          @click="changePage(page - 1)"
        >
          上一页
        </button>
        <span class="num text-[9px] text-[#718596]" data-testid="job-page-info">{{ page }}/{{ totalPages }}</span>
        <button
          class="h-7 rounded border border-[#d6e2ec] bg-white px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-60"
          type="button"
          data-testid="job-next-page"
          :disabled="page >= totalPages"
          @click="changePage(page + 1)"
        >
          下一页
        </button>
      </div>
    </div>
  </section>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { fetchImportResult, type ImportResult } from '../../api/imports'

/**
 * 导入结果面板：顶部四统计标签 + 岗位分页列表 + 右侧四质量指标（口径=本次导入批次，ASM-09）。
 * 异步打标未完成时轮询结果，完成后自动刷新；超时显式提示手动刷新（AC-80/INV-09）。
 * Implements: spec.md#REQ-06、AC-80、INV-09、UH-09；plan.md#3.2 ImportResultVO。
 */

const props = defineProps<{ taskId: number }>()

const PAGE_SIZE = 10
const POLL_INTERVAL_MS = 3000
const POLL_TIMEOUT_MS = 180_000

const result = ref<ImportResult | null>(null)
const page = ref(1)
const errorMessage = ref('')
const refreshHint = ref('')
let pollTimer: ReturnType<typeof setTimeout> | null = null
let polling = false
let pollStartedAt = 0

function isTaggingPending(): boolean {
  const rate = result.value?.quality.tagNormalizationRate
  return typeof rate === 'string' && rate.includes('标注进行中')
}

function stopPolling(): void {
  if (pollTimer) {
    clearTimeout(pollTimer)
    pollTimer = null
  }
  polling = false
}

/** 打标未完成时按固定间隔重新拉取结果；超过上限停止并显式提示，不无限轮询。 */
function schedulePoll(): void {
  if (!isTaggingPending()) {
    return
  }
  if (Date.now() - pollStartedAt >= POLL_TIMEOUT_MS) {
    refreshHint.value = '打标仍在进行中，请稍后手动刷新或切换分页'
    polling = false
    return
  }
  pollTimer = setTimeout(() => {
    void (async () => {
      await load()
      schedulePoll()
    })()
  }, POLL_INTERVAL_MS)
}

const totalPages = computed(() => {
  const total = result.value?.jobPage.total ?? 0
  return Math.max(1, Math.ceil(total / PAGE_SIZE))
})

/** 分母为 0 时后端返回 null，显式展示“无法计算”，不伪造 0%。 */
const requiredCompleteText = computed(() => {
  const rate = result.value?.quality.requiredFieldCompleteRate
  return typeof rate === 'number' ? `${rate}%` : '无法计算'
})

/** 必填字段完整率进度条宽度；无法计算时按 0 展示，避免伪造。 */
const requiredRatePercent = computed(() => {
  const rate = result.value?.quality.requiredFieldCompleteRate
  return typeof rate === 'number' ? Math.max(0, Math.min(100, rate)) : 0
})

/** 打标未完成时后端返回“标注进行中”，显式展示文本而不展示数值（INV-09）。 */
const tagNormalizationText = computed(() => {
  const rate = result.value?.quality.tagNormalizationRate
  if (typeof rate === 'number') {
    return `${rate}%`
  }
  return rate ? String(rate) : '无法计算'
})

onMounted(load)
onBeforeUnmount(stopPolling)

async function load(): Promise<void> {
  errorMessage.value = ''
  try {
    result.value = await fetchImportResult(props.taskId, page.value, PAGE_SIZE)
    if (!isTaggingPending()) {
      stopPolling()
      refreshHint.value = ''
      return
    }
    if (!polling) {
      polling = true
      pollStartedAt = Date.now()
      refreshHint.value = ''
      schedulePoll()
    }
  } catch (error) {
    stopPolling()
    errorMessage.value = error instanceof Error ? error.message : '加载导入结果失败，请稍后重试'
  }
}

async function changePage(target: number): Promise<void> {
  if (target < 1 || target > totalPages.value) {
    return
  }
  page.value = target
  await load()
}
</script>
