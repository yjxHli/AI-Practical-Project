<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  fetchCollectExecutions,
  fetchCollectTasks,
  runCollectTask,
  updateCollectTask,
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
const togglingId = ref<number | null>(null)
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

/** 数据源启停：复用采集任务更新接口，提交完整配置仅切换 enabled。 */
async function toggleEnabled(task: CollectTask): Promise<void> {
  togglingId.value = task.id
  message.value = ''
  try {
    const updated = await updateCollectTask(task.id, {
      taskName: task.taskName,
      sourceChannel: task.sourceChannel,
      sourceType: task.sourceType,
      targetUrl: task.targetUrl,
      frequency: task.frequency,
      incremental: task.incremental,
      enabled: !task.enabled
    })
    tasks.value = tasks.value.map((item) => (item.id === updated.id ? updated : item))
    message.value = `数据源已${updated.enabled ? '启用' : '停用'}`
  } catch (cause) {
    message.value = messageOf(cause)
  } finally {
    togglingId.value = null
  }
}

function goConfig(): void {
  void router.push('/import')
}
</script>

<template>
  <section class="grid grid-cols-12 gap-4" data-testid="data-source-panel">
    <article class="col-span-12 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8">
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">数据源配置</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">招聘平台、产业园区与统计公报的接入配置及同步状态</p>
        </div>
        <div class="flex items-center gap-2">
          <button class="h-7 rounded border border-[#d6e2ec] px-2.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc]" type="button" @click="load">
            刷新
          </button>
          <button class="flex h-7 items-center gap-1 rounded bg-[#eef6fc] px-2.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]" type="button" @click="goConfig">
            配置采集任务
          </button>
        </div>
      </div>

      <p v-if="message" class="mx-4 mt-2 rounded-sm border border-[#f0ddb8] bg-[#fffaf3] px-3 py-2 text-[9px] text-[#96661e]" data-testid="datasource-message">
        {{ message }}
      </p>
      <p v-if="error" class="mx-4 mt-2 rounded-sm border border-[#efc7c3] bg-[#fdf4f3] px-3 py-2 text-[9px] text-[#a8382f]" data-testid="datasource-error">
        {{ error }}
      </p>

      <p v-if="loading" class="px-4 py-4 text-center text-[9px] text-[#93a1af]">加载中…</p>
      <p v-else-if="tasks.length === 0" class="px-4 py-4 text-center text-[9px] text-[#93a1af]" data-testid="datasource-empty">
        暂无数据源，请先配置采集任务
      </p>
      <div v-else class="overflow-x-auto">
        <table class="w-full min-w-[740px] border-collapse text-left">
          <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
            <tr>
              <th class="px-4 py-2.5 font-medium">数据源</th>
              <th class="px-3 py-2.5 font-medium">类型</th>
              <th class="px-3 py-2.5 font-medium">更新频率</th>
              <th class="px-3 py-2.5 font-medium">最近同步</th>
              <th class="px-3 py-2.5 font-medium">状态</th>
              <th class="px-4 py-2.5 text-right font-medium">操作</th>
            </tr>
          </thead>
          <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
            <template v-for="task in tasks" :key="task.id">
              <tr class="hover:bg-[#fafcfe]" data-testid="datasource-row">
                <td class="px-4 py-2.5">
                  <div class="flex items-center gap-2">
                    <span class="grid h-6 w-6 place-items-center rounded bg-[#eaf4fc]">
                      <svg class="ic text-[13px] text-[#2a709f]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
                    </span>
                    <div>
                      <div class="font-medium text-[#2c4a60]">{{ task.taskName }}</div>
                      <div class="text-[8px] text-[#94a2af]">{{ task.sourceChannel }}</div>
                    </div>
                  </div>
                </td>
                <td class="px-3 py-2.5">{{ typeLabel(task.sourceType) }}</td>
                <td class="px-3 py-2.5">{{ frequencyLabel(task.frequency) }}</td>
                <td class="px-3 py-2.5 text-[#75899a]">{{ dateText(latestExecution(task.id)?.createdAt) }}</td>
                <td class="px-3 py-2.5">
                  <span
                    class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                    :class="task.enabled
                      ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                      : 'border-[#dae2ea] bg-[#f5f7f9] text-[#748696]'"
                  >
                    {{ task.enabled ? '启用' : '停用' }}
                  </span>
                </td>
                <td class="px-4 py-2.5">
                  <div class="flex flex-wrap items-center justify-end gap-2">
                    <button
                      class="text-[8.5px] text-[#236a9b] hover:underline disabled:cursor-not-allowed disabled:opacity-40"
                      type="button"
                      :disabled="!task.enabled || runningId === task.id"
                      data-testid="datasource-run"
                      @click="run(task)"
                    >
                      {{ runningId === task.id ? '同步中…' : '立即同步' }}
                    </button>
                    <button class="text-[8.5px] text-[#236a9b] hover:underline" type="button" data-testid="datasource-executions" @click="toggleExecutions(task)">
                      执行记录
                    </button>
                    <button
                      class="text-[8.5px] hover:underline disabled:cursor-not-allowed disabled:opacity-40"
                      :class="task.enabled ? 'text-[#a8382f]' : 'text-[#177f59]'"
                      type="button"
                      :disabled="togglingId === task.id"
                      data-testid="datasource-toggle"
                      @click="toggleEnabled(task)"
                    >
                      {{ togglingId === task.id ? '处理中…' : task.enabled ? '停用' : '启用' }}
                    </button>
                  </div>
                </td>
              </tr>
              <tr v-if="expandedId === task.id" class="bg-[#f8fbfe]">
                <td colspan="6" class="px-4 py-2.5">
                  <div v-if="(executions[task.id] ?? []).length > 0" class="space-y-1">
                    <div
                      v-for="execution in executions[task.id] ?? []"
                      :key="execution.taskCode + execution.createdAt"
                      class="flex flex-wrap items-center gap-3 rounded-sm border border-[#edf2f6] bg-white px-2.5 py-1.5 text-[8.5px] text-[#637b8e]"
                      data-testid="datasource-execution"
                    >
                      <span class="font-mono text-[8px] text-[#4e6a80]">{{ execution.taskCode }}</span>
                      <span :class="execution.collectStatus === 'FAILED' ? 'text-[#a8382f]' : 'text-[#177f59]'">
                        {{ executionStatus(execution.collectStatus) }}
                      </span>
                      <span>{{ dateText(execution.createdAt) }}</span>
                      <span v-if="execution.totalRecords !== null">导入 {{ execution.totalRecords }} 条</span>
                      <span v-if="execution.errorMessage" class="text-[#a8382f]">{{ execution.errorMessage }}</span>
                    </div>
                  </div>
                  <span v-else class="text-[9px] text-[#93a1af]">暂无执行记录</span>
                </td>
              </tr>
            </template>
          </tbody>
        </table>
      </div>

      <div class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
        <span>当前支持采集任务的文件拉取与手工补录；API 接口与爬虫接入本期不实现</span>
        <span>接口异常将自动通知数据运营人员</span>
      </div>
    </article>

    <aside class="col-span-12 space-y-4 xl:col-span-4">
      <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">同步概览</h3>
          </div>
          <span class="flex items-center gap-1 text-[8px] text-[#1a7d5b]">
            <span class="h-1.5 w-1.5 rounded-full bg-[#2b8d6e]"></span>运行中
          </span>
        </div>
        <div class="mt-3 space-y-2">
          <div class="rounded-sm border border-[#dce8f2] bg-[#f8fbfe] p-2.5">
            <div class="flex items-center justify-between text-[9px]">
              <span class="font-medium text-[#3e5d74]">数据源总数</span>
              <span class="num text-[#637f93]">{{ tasks.length }} 个</span>
            </div>
          </div>
          <div class="rounded-sm border border-[#edf2f6] p-2.5">
            <div class="flex items-center justify-between text-[9px]">
              <span class="text-[#4e677a]">启用 / 停用</span>
              <span class="num text-[#637f93]">{{ enabledCount }} / {{ disabledCount }}</span>
            </div>
          </div>
          <div class="rounded-sm border border-[#edf2f6] p-2.5">
            <div class="flex items-center justify-between text-[9px]">
              <span class="text-[#4e677a]">最近同步</span>
              <span class="num text-[#637f93]">{{ dateText(latestSync) }}</span>
            </div>
          </div>
        </div>
      </article>

      <article class="rounded-md border border-[#dbe5ef] bg-white p-4">
        <div class="flex items-center gap-2">
          <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">接入说明</h3>
        </div>
        <p class="mt-3 rounded-sm bg-[#f7fafc] px-2.5 py-2 text-[8px] leading-4 text-[#8192a1]">
          数据来源为采集任务（文件/模板拉取）与手工补录；配置化爬虫与第三方接口接入不在本期范围。
        </p>
        <button class="mt-3 flex h-7 w-full items-center justify-center gap-1 rounded border border-[#d1dfea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]" type="button" @click="goConfig">
          前往采集任务配置
        </button>
      </article>
    </aside>
  </section>
</template>
