<template>
  <section class="rounded-md border border-[#dbe5ef] bg-white p-4">
    <div class="flex items-center justify-between">
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">最近导入任务</h3>
      </div>
      <button
        class="text-[9px] text-[#236a9b] hover:underline"
        type="button"
        data-testid="task-open-all"
        @click="toggleAll"
      >
        {{ expanded ? '收起' : '查看全部' }}
      </button>
    </div>

    <div class="mt-3 flex flex-wrap items-center gap-2">
      <div class="flex h-7 min-w-[120px] flex-1 items-center gap-1.5 rounded border border-[#d8e3ed] bg-white px-2">
        <svg class="ic text-[13px] text-[#8999a8]" aria-hidden="true"><use href="#i-magnifer-linear" /></svg>
        <input
          v-model="keyword"
          class="w-full bg-transparent text-[10px] outline-none placeholder:text-[#a0acb8]"
          data-testid="task-search"
          placeholder="按任务编码/文件名搜索"
          @keyup.enter="onSearch"
        />
      </div>
      <select v-model="statusFilter" class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[9px] text-[#425c71] outline-none" data-testid="status-filter">
        <option value="">全部状态</option>
        <option value="PENDING">待处理</option>
        <option value="PROCESSED">已处理</option>
        <option value="ANALYZING">分析中</option>
        <option value="COMPLETED">已完成</option>
        <option value="FAILED">失败</option>
      </select>
      <button
        class="h-7 rounded bg-[#0f5b95] px-3 text-[10px] font-medium text-white hover:bg-[#0b4b7c]"
        type="button"
        data-testid="task-search-submit"
        @click="onSearch"
      >
        查询
      </button>
    </div>

    <p v-if="errorMessage" class="mt-2 rounded-sm border border-[#f0c8bf] bg-[#fff4f1] px-2.5 py-1.5 text-[9px] text-[#a8382f]" data-testid="task-list-error">{{ errorMessage }}</p>
    <p v-if="feedback" class="mt-2 rounded-sm border border-[#cfe3d9] bg-[#f2fbf7] px-2.5 py-1.5 text-[9px] text-[#177f59]" data-testid="task-list-feedback">{{ feedback }}</p>
    <p v-if="records.length === 0" class="py-5 text-center text-[9px] text-[#93a1af]" data-testid="task-list-empty">暂无导入任务</p>

    <ul
      v-if="records.length > 0"
      class="mt-2 divide-y divide-[#edf2f6]"
      :class="expanded ? 'max-h-[320px] overflow-y-auto pr-1' : ''"
    >
      <li
        v-for="(record, index) in records"
        :key="record.id"
        v-show="expanded || index < PREVIEW_SIZE"
        class="py-2.5"
        :data-testid="`task-row-${record.id}`"
      >
        <div class="flex items-center justify-between gap-2">
          <span class="truncate text-[10px] font-medium text-[#2c4a60]">{{ record.fileName }}</span>
          <span class="shrink-0 rounded-sm px-1.5 py-0.5 text-[8px]" :class="statusClass(record.status)" :data-testid="`status-${record.id}`">
            {{ statusLabel(record.status) }}
          </span>
        </div>
        <div class="mt-0.5 flex flex-wrap items-center gap-2 text-[8px] text-[#93a1ae]">
          <span>{{ record.taskCode }}</span>
          <span>{{ dayTime(record.createdAt) }}</span>
          <span>{{ record.totalRecords.toLocaleString('zh-CN') }} 条</span>
        </div>
        <span
          v-if="isStalePending(record)"
          :data-testid="`timeout-hint-${record.id}`"
          class="mt-1 block text-[8px] text-[#96661e]"
        >
          待处理超过 30 分钟，系统将自动删除该任务
        </span>
        <div class="mt-1 flex flex-wrap items-center gap-2 text-[9px]">
          <button
            v-if="record.status === 'PENDING'"
            class="text-[#236a9b] hover:underline"
            type="button"
            :data-testid="`resume-${record.id}`"
            @click="emit('resume-mapping', record.id)"
          >
            继续确认映射
          </button>
          <button
            v-if="hasResult(record)"
            class="text-[#236a9b] hover:underline"
            type="button"
            :data-testid="`view-result-${record.id}`"
            @click="emit('view-result', record.id, record.taskCode)"
          >
            查看结果
          </button>
          <template v-if="record.status === 'FAILED'">
            <span :data-testid="`failure-hint-${record.id}`" class="text-[8px] text-[#a8382f]">
              打标失败，诊断信息见服务日志，可重试
            </span>
            <button class="text-[#236a9b] hover:underline" type="button" :data-testid="`retry-${record.id}`" @click="onRetry(record.id)">重试</button>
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
  'view-result': [taskId: number, taskCode: string]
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

/** 任务状态徽标配色（原型：完成绿、分析蓝、失败红、待处理橙）。 */
function statusClass(status: string): string {
  if (status === 'COMPLETED' || status === 'PROCESSED') {
    return 'bg-[#eaf7f1] text-[#1a7d5b]'
  }
  if (status === 'ANALYZING') {
    return 'bg-[#eef5fb] text-[#2c6288]'
  }
  if (status === 'FAILED') {
    return 'bg-[#fff4f1] text-[#a8382f]'
  }
  return 'bg-[#fff5e5] text-[#96661e]'
}

const records = ref<ImportTaskListItem[]>([])
const keyword = ref('')
const statusFilter = ref('')
const errorMessage = ref('')
const feedback = ref('')
/** 卡片默认只展示最近 3 条，展开后查看全部（列表内部滚动）。 */
const PREVIEW_SIZE = 3
const expanded = ref(false)

function toggleAll(): void {
  expanded.value = !expanded.value
}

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

/** 相对日期时间：今日/昨日 HH:mm，更早显示 MM-DD HH:mm（与原型“今日 02:18”一致）。 */
function dayTime(value: string): string {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return value.replace('T', ' ').slice(0, 16)
  }
  const now = new Date()
  const yesterday = new Date(now)
  yesterday.setDate(now.getDate() - 1)
  const hh = String(date.getHours()).padStart(2, '0')
  const mm = String(date.getMinutes()).padStart(2, '0')
  if (date.toDateString() === now.toDateString()) {
    return `今日 ${hh}:${mm}`
  }
  if (date.toDateString() === yesterday.toDateString()) {
    return `昨日 ${hh}:${mm}`
  }
  return `${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')} ${hh}:${mm}`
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
