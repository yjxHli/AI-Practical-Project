<template>
  <section data-testid="step-validate">
    <h3 class="text-[13px] font-semibold text-[#17344f]">数据质量校验结果</h3>
    <p class="mt-1 text-[10px] text-[#8b9aa9]">数据校验已完成并入正式库；下一步将自动触发岗位标准化与技能分析。</p>
    <ImportResultPanel :task-id="taskId" />
    <p v-if="exportError" class="mt-2 text-[10px] text-[#a8382f]" data-testid="export-error">{{ exportError }}</p>
    <div class="mt-4 flex flex-wrap items-center justify-end gap-2">
      <button
        class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc]"
        type="button"
        data-testid="export-abnormal"
        @click="exportAbnormal"
      >
        <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
        导出异常记录
      </button>
      <button
        class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
        type="button"
        data-testid="to-analysis"
        @click="$emit('to-analysis')"
      >
        开始自动分析
        <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
      </button>
    </div>
  </section>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { exportAbnormalRecords } from '../../api/imports'
import ImportResultPanel from './ImportResultPanel.vue'

/**
 * 步骤3 数据质量校验结果：复用批次结果面板（四统计+岗位表+质量指标），
 * 提供异常记录导出与进入自动分析入口；校验由系统在映射确认后自动执行（spec v2.3）。
 * Implements: spec.md#REQ-05、REQ-06、AC-56、AC-80；plan.md#3.3。
 */

const props = defineProps<{ taskId: number }>()
defineEmits<{ (e: 'to-analysis'): void }>()

const exportError = ref('')

async function exportAbnormal(): Promise<void> {
  exportError.value = ''
  try {
    const blob = await exportAbnormalRecords(props.taskId)
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = url
    link.download = `abnormal-records-${props.taskId}.csv`
    link.click()
    URL.revokeObjectURL(url)
  } catch (error) {
    exportError.value = error instanceof Error ? error.message : '导出异常记录失败'
  }
}
</script>

