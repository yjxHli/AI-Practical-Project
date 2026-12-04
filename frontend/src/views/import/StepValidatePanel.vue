<template>
  <section data-testid="step-validate">
    <h2>数据质量校验结果</h2>
    <p class="muted">数据校验已完成并入正式库；下一步将自动触发岗位标准化与技能分析。</p>
    <ImportResultPanel :task-id="taskId" />
    <p v-if="exportError" class="error" data-testid="export-error">{{ exportError }}</p>
    <div class="actions">
      <button data-testid="export-abnormal" @click="exportAbnormal">导出异常记录</button>
      <button class="primary" data-testid="to-analysis" @click="$emit('to-analysis')">
        开始自动分析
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

<style scoped>
.muted {
  color: #6b7280;
}
.error {
  color: #dc2626;
}
.actions {
  display: flex;
  gap: 12px;
  margin-top: 16px;
}
.primary {
  background: #1d4ed8;
  color: #fff;
  border: none;
  border-radius: 4px;
  padding: 8px 16px;
}
</style>
