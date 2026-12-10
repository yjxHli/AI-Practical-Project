<script setup lang="ts">
import { ref } from 'vue'
import type { ExportFormat } from '../api/exports'

/**
 * 导出按钮组（PDF/Excel 二选）：调用页面传入的导出处理器，成功后触发浏览器下载，失败显式提示。
 * 只读组件，仅触发文件下载，不提供任何数据修改入口；所有登录角色可见。
 * Implements: spec.md#REQ-73、AC-89~91；plan.md#3.2 报告导出。
 */

const props = defineProps<{
  handler: (format: ExportFormat) => Promise<Blob>
  filenameBase: string
  pdfLabel?: string
  excelLabel?: string
}>()

const exporting = ref<ExportFormat | null>(null)
const error = ref('')

function save(blob: Blob, format: ExportFormat): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `${props.filenameBase}.${format === 'pdf' ? 'pdf' : 'xlsx'}`
  link.click()
  URL.revokeObjectURL(url)
}

async function run(format: ExportFormat): Promise<void> {
  exporting.value = format
  error.value = ''
  try {
    const blob = await props.handler(format)
    save(blob, format)
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '导出失败，请稍后重试'
  } finally {
    exporting.value = null
  }
}
</script>

<template>
  <div class="export-actions flex flex-wrap items-center gap-2" data-testid="export-actions">
    <button
      class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc] disabled:opacity-60"
      type="button"
      data-testid="export-pdf"
      :disabled="exporting !== null"
      @click="run('pdf')"
    >
      <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
      {{ pdfLabel ?? '导出 PDF' }}
    </button>
    <button
      class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc] disabled:opacity-60"
      type="button"
      data-testid="export-excel"
      :disabled="exporting !== null"
      @click="run('excel')"
    >
      <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
      {{ excelLabel ?? '导出 Excel' }}
    </button>
    <p v-if="error" class="text-[10px] text-[#b91c1c]" data-testid="export-error">{{ error }}</p>
  </div>
</template>

<style scoped>
.export-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
</style>
