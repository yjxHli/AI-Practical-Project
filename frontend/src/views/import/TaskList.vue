<template>
  <section class="task-list">
    <div class="task-list-head">
      <h3>最近导入任务</h3>
      <button class="link-btn" data-testid="task-refresh" @click="load">刷新</button>
    </div>

    <div class="task-search">
      <input
        v-model="keyword"
        data-testid="task-search"
        placeholder="按任务编码/文件名搜索"
        @keyup.enter="onSearch"
      />
      <select v-model="statusFilter" data-testid="status-filter">
        <option value="">全部状态</option>
        <option value="PENDING">待处理</option>
        <option value="PROCESSED">已处理</option>
        <option value="ANALYZING">分析中</option>
        <option value="COMPLETED">已完成</option>
        <option value="FAILED">失败</option>
      </select>
      <button data-testid="task-search-submit" @click="onSearch">搜索</button>
    </div>

    <p v-if="errorMessage" class="alert" data-testid="task-list-error">{{ errorMessage }}</p>
    <p v-if="feedback" class="feedback" data-testid="task-list-feedback">{{ feedback }}</p>
    <p v-if="records.length === 0" class="empty" data-testid="task-list-empty">暂无导入任务</p>

    <ul v-if="records.length > 0" class="task-items">
      <li v-for="record in records" :key="record.id" :data-testid="`task-row-${record.id}`">
        <div class="item-main">
          <span class="item-name">{{ record.fileName }}</span>
          <span
            class="status-chip"
            :class="`status-chip--${record.status.toLowerCase()}`"
            :data-testid="`status-${record.id}`"
          >
            {{ statusLabel(record.status) }}
          </span>
        </div>
        <div class="item-meta">
          <span>{{ record.taskCode }}</span>
          <span>{{ formatTime(record.createdAt) }}</span>
          <span>{{ record.totalRecords }} 条</span>
        </div>
        <span
          v-if="isStalePending(record)"
          :data-testid="`timeout-hint-${record.id}`"
          class="timeout-hint"
        >
          待处理超过 30 分钟，系统将自动删除该任务
        </span>
        <div class="item-actions">
          <button
            v-if="record.status === 'PENDING'"
            :data-testid="`resume-${record.id}`"
            @click="emit('resume-mapping', record.id)"
          >
            继续确认映射
          </button>
          <button
            v-if="hasResult(record)"
            :data-testid="`view-result-${record.id}`"
            @click="emit('view-result', record.id)"
          >
            查看结果
          </button>
          <template v-if="record.status === 'FAILED'">
            <span :data-testid="`failure-hint-${record.id}`" class="failure-hint">
              打标失败，诊断信息见服务日志，可重试
            </span>
            <button :data-testid="`retry-${record.id}`" @click="onRetry(record.id)">重试</button>
          </template>
        </div>
      </li>
    </ul>
  </section>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import {
  fetchImportTasks,
  retryTagging,
  type ImportTaskListItem
} from '../../api/imports'

/**
 * 导入任务列表：五态状态展示、失败诊断与重试入口、待处理超时删除提示、关键词/状态搜索；
 * 已导入任务可直接查看结果，待处理任务可继续确认映射（刷新后仍可访问）。
 * Implements: spec.md#REQ-06、AC-55、AC-58、AC-79、AC-80；plan.md#3.2 GET /imports/tasks。
 */

const emit = defineEmits<{
  'view-result': [taskId: number]
  'resume-mapping': [taskId: number]
}>()

const RESULT_STATUSES = new Set(['PROCESSED', 'ANALYZING', 'COMPLETED'])

const PENDING_TIMEOUT_MS = 30 * 60 * 1000
const STATUS_LABEL: Record<string, string> = {
  PENDING: '待处理',
  PROCESSED: '已处理',
  ANALYZING: '分析中',
  COMPLETED: '已完成',
  FAILED: '失败'
}

const records = ref<ImportTaskListItem[]>([])
const keyword = ref('')
const statusFilter = ref('')
const errorMessage = ref('')
const feedback = ref('')

onMounted(load)

async function load(): Promise<void> {
  errorMessage.value = ''
  try {
    const page = await fetchImportTasks({
      keyword: keyword.value.trim(),
      status: statusFilter.value
    })
    records.value = page.records
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

async function onSearch(): Promise<void> {
  feedback.value = ''
  await load()
}

async function onRetry(taskId: number): Promise<void> {
  errorMessage.value = ''
  feedback.value = ''
  try {
    await retryTagging(taskId)
    feedback.value = '已重新提交打标任务，请稍后刷新查看状态'
    await load()
  } catch (error) {
    errorMessage.value = messageOf(error)
  }
}

function statusLabel(status: string): string {
  return STATUS_LABEL[status] ?? status
}

function hasResult(record: ImportTaskListItem): boolean {
  return RESULT_STATUSES.has(record.status)
}

function isStalePending(record: ImportTaskListItem): boolean {
  return (
    record.status === 'PENDING' &&
    Date.now() - new Date(record.createdAt).getTime() > PENDING_TIMEOUT_MS
  )
}

function formatTime(value: string): string {
  return value.replace('T', ' ').slice(0, 16)
}

function messageOf(error: unknown): string {
  return error instanceof Error ? error.message : '加载任务失败，请稍后重试'
}
</script>

<style scoped>
.task-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 18px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: var(--color-surface, #ffffff);
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.task-list-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.task-list-head h3 {
  margin: 0;
  font-size: 15px;
  color: var(--color-text, #1f2a3d);
}

.link-btn {
  padding: 0;
  border: none;
  background: transparent;
  color: var(--color-accent, #2f6bff);
  font-size: 12px;
}

.task-search {
  display: flex;
  gap: 6px;
}

.task-search input {
  flex: 1;
  min-width: 0;
}

.task-search select {
  max-width: 96px;
}

.task-search button {
  padding: 6px 10px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 6px;
  background: var(--color-surface, #ffffff);
  color: var(--color-text, #1f2a3d);
  font-size: 12px;
}

.task-items {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 360px;
  overflow: auto;
}

.task-items li {
  padding: 10px 12px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 8px;
  background: #fbfcfe;
}

.item-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.item-name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: var(--color-text, #1f2a3d);
}

.item-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 4px;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}

.item-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 8px;
  margin-top: 6px;
}

.item-actions button {
  padding: 4px 10px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 6px;
  background: var(--color-surface, #ffffff);
  color: var(--color-accent, #2f6bff);
  font-size: 12px;
}

.status-chip {
  flex: 0 0 auto;
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 11px;
  background: #eef2f8;
  color: var(--color-text-muted, #7b8798);
}

.status-chip--completed {
  background: #e7f6ef;
  color: var(--color-success, #22a06b);
}

.status-chip--analyzing {
  background: #e8f0ff;
  color: var(--color-accent, #2f6bff);
}

.status-chip--pending {
  background: #fdf3e3;
  color: var(--color-warning, #d98b1f);
}

.status-chip--failed {
  background: #fdecec;
  color: var(--color-danger, #d14343);
}

.timeout-hint,
.failure-hint {
  display: block;
  margin-top: 4px;
  color: var(--color-warning, #d98b1f);
  font-size: 11px;
}

.failure-hint {
  color: var(--color-danger, #d14343);
}

.alert {
  margin: 0;
  color: var(--color-danger, #d14343);
  font-size: 12px;
}

.feedback {
  margin: 0;
  color: var(--color-success, #22a06b);
  font-size: 12px;
}

.empty {
  margin: 0;
  color: var(--color-text-muted, #7b8798);
  font-size: 12px;
}
</style>
