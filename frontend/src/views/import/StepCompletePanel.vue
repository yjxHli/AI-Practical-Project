<template>
  <section data-testid="step-complete">
    <h2>数据导入与分析已完成</h2>
    <p class="muted">招聘数据已写入产业数据库，相关报表与分析洞察已同步更新。</p>
    <p v-if="errorMessage" class="error" data-testid="complete-error">{{ errorMessage }}</p>

    <div class="metrics">
      <div class="metric">
        <span>任务编号</span>
        <strong data-testid="complete-task-code">{{ taskCode || '-' }}</strong>
      </div>
      <div class="metric">
        <span>有效记录</span>
        <strong data-testid="complete-valid-records">{{ validRecords }}</strong>
      </div>
      <div class="metric">
        <span>数据质量</span>
        <strong data-testid="complete-quality">{{ qualityRate.toFixed(1) }}%</strong>
      </div>
    </div>

    <div class="actions">
      <RouterLink class="button primary" to="/dashboard">查看产业看板</RouterLink>
      <RouterLink class="button" to="/analysis">进入岗位分析</RouterLink>
      <button data-testid="restart-import" @click="$emit('restart')">继续导入</button>
    </div>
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

<style scoped>
.muted {
  color: #6b7280;
}
.error {
  color: #dc2626;
}
.metrics {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(180px, 1fr));
  gap: 12px;
  margin: 16px 0;
}
.metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 12px;
  background: #f9fafb;
  border-radius: 8px;
}
.actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  align-items: center;
}
.button {
  display: inline-flex;
  align-items: center;
  border: 1px solid #d1d5db;
  border-radius: 4px;
  padding: 8px 16px;
  text-decoration: none;
  color: inherit;
}
.button.primary {
  background: #1d4ed8;
  border-color: #1d4ed8;
  color: #fff;
}
</style>
