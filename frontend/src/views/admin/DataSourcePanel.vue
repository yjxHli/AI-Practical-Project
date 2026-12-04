<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  fetchCollectExecutions,
  fetchCollectTasks,
  runCollectTask,
  type CollectExecution,
  type CollectTask
} from '../../api/collect'
import { ApiError } from '../../types/api'

/**
 * 系统管理-数据源配置：展示采集任务（文件/模板拉取）作为数据源清单，
 * 支持手动同步、查看执行记录与跳转采集任务配置。
 * 本期仅文件拉取与手工补录；API 接口与爬虫接入不实现（spec C-14/C-18）。
 * Implements: spec.md#REQ-75、AC-93；plan.md#3.1 /admin 数据源配置。
 */

const router = useRouter()

const tasks = ref<CollectTask[]>([])
const executions = ref<Record<number, CollectExecution[]>>({})
const expandedId = ref<number | null>(null)
const loading = ref(false)
const runningId = ref<number | null>(null)
const error = ref('')
const message = ref('')

const TYPE_LABELS: Record<string, string> = {
  FILE: '文件拉取',
  TEMPLATE: '模板文件'
}
const FREQUENCY_LABELS: Record<string, string> = {
  DAILY: '每日',
  WEEKLY: '每周',
  MONTHLY: '每月'
}

const enabledCount = computed(() => tasks.value.filter((task) => task.enabled).length)
const disabledCount = computed(() => tasks.value.filter((task) => !task.enabled).length)
const latestSync = computed(() => {
  const times = tasks.value
    .map((task) => latestExecution(task.id)?.createdAt)
    .filter((value): value is string => Boolean(value))
    .sort()
  return times.length > 0 ? times[times.length - 1] : null
})

onMounted(() => {
  void load()
})

function latestExecution(taskId: number): CollectExecution | null {
  const list = executions.value[taskId]
  return list && list.length > 0 ? list[0] : null
}

function typeLabel(value: string): string {
  return TYPE_LABELS[value] ?? value
}

function frequencyLabel(value: string): string {
  return FREQUENCY_LABELS[value] ?? value
}

function executionStatus(value: string): string {
  if (value === 'SUCCESS') {
    return '成功'
  }
  if (value === 'FAILED') {
    return '失败'
  }
  return value
}

function dateText(value: string | null | undefined): string {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function messageOf(cause: unknown): string {
  return cause instanceof ApiError ? cause.message : '操作失败，请稍后重试'
}

async function load(): Promise<void> {
  loading.value = true
  error.value = ''
  try {
    tasks.value = await fetchCollectTasks()
  } catch (cause) {
    tasks.value = []
    executions.value = {}
    error.value = messageOf(cause)
    loading.value = false
    return
  }
  const settled = await Promise.allSettled(
    tasks.value.map(async (task) => {
      const list = await fetchCollectExecutions(task.id)
      return [task.id, list] as const
    })
  )
  const next: Record<number, CollectExecution[]> = {}
  let failed = false
  for (const result of settled) {
    if (result.status === 'fulfilled') {
      next[result.value[0]] = result.value[1]
    } else {
      failed = true
    }
  }
  executions.value = next
  if (failed) {
    message.value = '部分数据源的执行记录加载失败，请稍后刷新重试'
  }
  loading.value = false
}

async function run(task: CollectTask): Promise<void> {
  runningId.value = task.id
  message.value = ''
  try {
    const result = await runCollectTask(task.id)
    message.value =
      result.runId === null
        ? '任务已停用，未执行同步'
        : `已触发同步，导入任务编号 ${result.runId}`
    await load()
  } catch (cause) {
    message.value = messageOf(cause)
  } finally {
    runningId.value = null
  }
}

function toggleExecutions(task: CollectTask): void {
  expandedId.value = expandedId.value === task.id ? null : task.id
}

function goConfig(): void {
  void router.push('/import')
}
</script>

<template>
  <section class="datasource-view" data-testid="data-source-panel">
    <div class="datasource-grid">
      <section class="panel">
        <header class="panel-head">
          <div>
            <h3>数据源配置</h3>
            <p class="muted">维护平台、产业数据与校内核心数据的接入配置与同步状态</p>
          </div>
          <div class="head-actions">
            <button type="button" @click="load">刷新</button>
            <button type="button" @click="goConfig">配置采集任务</button>
          </div>
        </header>

        <p v-if="message" class="hint" data-testid="datasource-message">{{ message }}</p>
        <p v-if="error" class="error" data-testid="datasource-error">{{ error }}</p>
        <p v-if="loading" class="muted">加载中…</p>
        <p v-else-if="tasks.length === 0" class="muted" data-testid="datasource-empty">
          暂无数据源，请先配置采集任务
        </p>
        <table v-else class="data-table">
          <thead>
            <tr>
              <th>数据源</th>
              <th>类型</th>
              <th>同步频率</th>
              <th>最近同步</th>
              <th>状态</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <template v-for="task in tasks" :key="task.id">
              <tr data-testid="datasource-row">
                <td>
                  <strong>{{ task.taskName }}</strong>
                  <small class="muted">{{ task.sourceChannel }}</small>
                </td>
                <td>{{ typeLabel(task.sourceType) }}</td>
                <td>{{ frequencyLabel(task.frequency) }}</td>
                <td>{{ dateText(latestExecution(task.id)?.createdAt) }}</td>
                <td>
                  <span class="tag" :class="task.enabled ? 'tag-green' : 'tag-grey'">
                    {{ task.enabled ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="row-actions">
                  <button
                    type="button"
                    :disabled="!task.enabled || runningId === task.id"
                    data-testid="datasource-run"
                    @click="run(task)"
                  >
                    {{ runningId === task.id ? '同步中…' : '立即同步' }}
                  </button>
                  <button type="button" data-testid="datasource-executions" @click="toggleExecutions(task)">
                    执行记录
                  </button>
                </td>
              </tr>
              <tr v-if="expandedId === task.id">
                <td colspan="6" class="executions">
                  <template v-if="(executions[task.id] ?? []).length > 0">
                    <div
                      v-for="execution in executions[task.id] ?? []"
                      :key="execution.taskCode + execution.createdAt"
                      class="execution-row"
                      data-testid="datasource-execution"
                    >
                      <span>{{ execution.taskCode }}</span>
                      <span>{{ executionStatus(execution.collectStatus) }}</span>
                      <span>{{ dateText(execution.createdAt) }}</span>
                      <span v-if="execution.totalRecords !== null">导入 {{ execution.totalRecords }} 条</span>
                      <span v-if="execution.errorMessage" class="error">{{ execution.errorMessage }}</span>
                    </div>
                  </template>
                  <span v-else class="muted">暂无执行记录</span>
                </td>
              </tr>
            </template>
          </tbody>
        </table>

        <p class="note muted">
          当前支持采集任务的文件拉取与手工补录；API 接口与爬虫接入本期不实现。
        </p>
      </section>

      <aside class="side-stack">
        <section class="panel">
          <h3>同步概览</h3>
          <div class="summary-row">
            <span class="muted">数据源总数</span>
            <strong>{{ tasks.length }}</strong>
          </div>
          <div class="summary-row">
            <span class="muted">启用 / 停用</span>
            <strong>{{ enabledCount }} / {{ disabledCount }}</strong>
          </div>
          <div class="summary-row">
            <span class="muted">最近同步</span>
            <strong>{{ dateText(latestSync) }}</strong>
          </div>
        </section>

        <section class="panel">
          <h3>接入说明</h3>
          <p class="muted">
            数据来源为采集任务（文件/模板拉取）与手工补录；配置化爬虫与第三方接口接入不在本期范围。
          </p>
          <button type="button" @click="goConfig">前往采集任务配置</button>
        </section>
      </aside>
    </div>
  </section>
</template>

<style scoped>
.datasource-view {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.datasource-grid {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 320px;
  gap: 16px;
  align-items: start;
}

.panel {
  padding: 18px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 10px;
  background: var(--color-surface, #ffffff);
  box-shadow: 0 1px 2px rgba(16, 24, 40, 0.04);
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.panel-head h3,
.panel h3 {
  margin: 0 0 12px;
  font-size: 15px;
  color: var(--color-text, #1f2a3d);
}

.panel-head p {
  margin: 0;
}

.head-actions {
  display: flex;
  gap: 8px;
}

button {
  padding: 6px 12px;
  border: 1px solid var(--color-border, #e6eaf2);
  border-radius: 6px;
  background: var(--color-surface, #ffffff);
  color: var(--color-text, #1f2a3d);
  cursor: pointer;
  font-size: 12px;
}

button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.data-table {
  width: 100%;
  margin-top: 12px;
  border-collapse: collapse;
  font-size: 13px;
}

.data-table th,
.data-table td {
  padding: 9px 10px;
  border-bottom: 1px solid var(--color-border, #e6eaf2);
  text-align: left;
}

.data-table th {
  color: var(--color-text-muted, #7b8798);
  font-weight: 500;
}

.data-table td small {
  display: block;
  margin-top: 2px;
}

.row-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.executions {
  background: #f8fafc;
}

.execution-row {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
  padding: 4px 0;
  font-size: 12px;
  color: var(--color-text-muted, #7b8798);
}

.summary-row {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 6px 0;
  border-bottom: 1px dashed var(--color-border, #e6eaf2);
  font-size: 13px;
}

.summary-row strong {
  color: var(--color-text, #1f2a3d);
}

.side-stack {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.note {
  margin: 12px 0 0;
  font-size: 12px;
}

.tag {
  padding: 2px 8px;
  border-radius: 10px;
  font-size: 12px;
}

.tag-green {
  background: #ecfdf5;
  color: #047857;
}

.tag-grey {
  background: #f3f4f6;
  color: #6b7280;
}

.hint {
  color: #1d4ed8;
  font-size: 12px;
}

.muted {
  color: var(--color-text-muted, #7b8798);
}

.error {
  color: #b91c1c;
}

@media (max-width: 1100px) {
  .datasource-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
