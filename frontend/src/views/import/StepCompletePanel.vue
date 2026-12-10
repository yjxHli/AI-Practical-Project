<template>
  <section class="mx-auto max-w-[620px] text-center" data-testid="step-complete">
    <div class="mx-auto grid h-16 w-16 place-items-center rounded-full bg-[#e7f6ef]">
      <svg class="ic text-[38px] text-[#218467]" aria-hidden="true"><use href="#i-check-circle-bold-duotone" /></svg>
    </div>
    <h4 class="mt-3 text-[18px] font-semibold text-[#1e4058]">数据导入与分析已完成</h4>
    <p class="mt-1 text-[10px] text-[#7f91a0]">招聘数据已写入产业数据库，相关看板与分析结果已同步更新。</p>
    <p v-if="errorMessage" class="mt-2 text-[10px] text-[#a8382f]" data-testid="complete-error">{{ errorMessage }}</p>

    <div class="mt-4 grid grid-cols-3 gap-2.5 text-left">
      <div class="rounded-sm border border-[#e0eaf2] bg-[#f9fbfd] p-3">
        <div class="text-[8.5px] text-[#8393a1]">任务编号</div>
        <div class="num mt-1 truncate text-[11px] font-semibold text-[#2f5069]" data-testid="complete-task-code">{{ taskCode || '-' }}</div>
      </div>
      <div class="rounded-sm border border-[#e0eaf2] bg-[#f9fbfd] p-3">
        <div class="text-[8.5px] text-[#8393a1]">有效记录</div>
        <div class="num mt-1 text-[11px] font-semibold text-[#2f5069]" data-testid="complete-valid-records">{{ validRecords }}</div>
      </div>
      <div class="rounded-sm border border-[#e0eaf2] bg-[#f9fbfd] p-3">
        <div class="text-[8.5px] text-[#8393a1]">数据质量</div>
        <div class="num mt-1 text-[11px] font-semibold text-[#16815b]" data-testid="complete-quality">{{ qualityRate.toFixed(1) }}%</div>
      </div>
    </div>

    <div class="mt-4 flex flex-wrap items-center justify-center gap-2">
      <RouterLink
        class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a]"
        to="/dashboard"
      >
        <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-widget-5-linear" /></svg>
        查看产业看板
      </RouterLink>
      <RouterLink
        class="flex h-8 items-center gap-1.5 rounded border border-[#cfdce7] bg-white px-4 text-[10px] text-[#3d617b] hover:bg-[#f7fafc]"
        to="/analysis"
      >
        <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-chart-2-linear" /></svg>
        进入岗位分析
      </RouterLink>
      <button
        class="h-8 rounded border border-[#cfdce7] bg-white px-4 text-[10px] text-[#3d617b] hover:bg-[#f7fafc]"
        type="button"
        data-testid="restart-import"
        @click="$emit('restart')"
      >
        继续导入
      </button>
    </div>
    <p class="mt-3 text-[8px] text-[#9aa7b4]">数据来源已记录至审计日志</p>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import { fetchImportAnalysis, fetchImportResult } from '../../api/imports'

/**
 * 步骤5 完成摘要：任务编号、有效记录、数据质量；提供看板/岗位分析跳转与继续导入。
 * Implements: spec.md#REQ-06、AC-80；plan.md#3.3。
 */

const props = defineProps<{ taskId: number }>()
defineEmits<{ (e: 'restart'): void }>()

const taskCode = ref('')
const validRecords = ref(0)
const qualityRate = ref(0)
const errorMessage = ref('')

onMounted(load)

async function load(): Promise<void> {
  errorMessage.value = ''
  try {
    const [analysis, result] = await Promise.all([
      fetchImportAnalysis(props.taskId),
      fetchImportResult(props.taskId, 1, 1)
    ])
    taskCode.value = analysis.taskCode
    qualityRate.value = analysis.dataQualityRate
    validRecords.value = result.validRecords
  } catch (error) {
    errorMessage.value = error instanceof Error ? error.message : '加载导入结果失败，请稍后重试'
  }
}
</script>

