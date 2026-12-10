import { computed, reactive, ref, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import {
  adoptSuggestion,
  fetchSuggestionTask,
  fetchSuggestions,
  generateSuggestions,
  preCheckSuggestion,
  type SuggestionEstimate,
  type SuggestionGenCommand,
  type SuggestionList,
  type SuggestionTaskProgress
} from '../api/suggestions'
import { useAsyncState, toAsyncError, type AsyncErrorState } from '../composables/useAsyncState'

/**
 * 专业调整建议 Store：生成预估/异步进度轮询、清单筛选、逐条采纳状态流转。
 * 不写业务规则，仅编排 API；完成/失败/冲突均显式暴露，不伪造状态。
 * Implements: spec.md#REQ-19、REQ-21、AC-24、AC-26；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

export interface SuggestionFilterState {
  type: string
  status: string
  reportId: number | null
}

/** 轮询参数：测试可注入 sleep 消除真实等待，生产使用默认间隔。 */
export interface PollOptions {
  intervalMs?: number
  maxAttempts?: number
  sleep?: (ms: number) => Promise<void>
}

function defaultSleep(ms: number): Promise<void> {
  return new Promise((resolve) => {
    setTimeout(resolve, ms)
  })
}

export const useSuggestionStore = defineStore('suggestion', () => {
  const filter = reactive<SuggestionFilterState>({ type: '', status: '', reportId: null })

  const listState = useAsyncState<SuggestionList>(() =>
    fetchSuggestions({
      type: filter.type || undefined,
      status: filter.status || undefined,
      reportId: filter.reportId ?? undefined
    })
  )
  const stats = computed(() => listState.data.value?.stats ?? null)
  const items = computed(() => listState.data.value?.items ?? [])

  const estimate = ref<SuggestionEstimate | null>(null)
  const estimating = ref(false)
  const estimateError = shallowRef<AsyncErrorState | null>(null)

  const task = ref<SuggestionTaskProgress | null>(null)
  const generating = ref(false)
  const taskError = shallowRef<AsyncErrorState | null>(null)

  const adoptingId = ref<number | null>(null)
  const adoptError = shallowRef<AsyncErrorState | null>(null)

  async function preCheck(
    command: SuggestionGenCommand
  ): Promise<SuggestionEstimate | null> {
    estimating.value = true
    estimateError.value = null
    try {
      estimate.value = await preCheckSuggestion(command)
      return estimate.value
    } catch (cause) {
      estimate.value = null
      estimateError.value = toAsyncError(cause)
      return null
    } finally {
      estimating.value = false
    }
  }

  /** 发起生成并轮询至完成/失败；失败包含业务错误与任务失败两种来源。 */
  async function generate(
    command: SuggestionGenCommand,
    options: PollOptions = {}
  ): Promise<SuggestionTaskProgress | null> {
    generating.value = true
    taskError.value = null
    task.value = null
    try {
      const accepted = await generateSuggestions(command)
      return await pollTask(accepted.taskId, options)
    } catch (cause) {
      taskError.value = toAsyncError(cause)
      return null
    } finally {
      generating.value = false
    }
  }

  async function pollTask(
    taskId: string,
    options: PollOptions = {}
  ): Promise<SuggestionTaskProgress> {
    const intervalMs = options.intervalMs ?? 2000
    const maxAttempts = options.maxAttempts ?? 150
    const sleep = options.sleep ?? defaultSleep
    for (let attempt = 0; attempt < maxAttempts; attempt += 1) {
      const progress = await fetchSuggestionTask(taskId)
      task.value = progress
      if (progress.status === 'COMPLETED') {
        return progress
      }
      if (progress.status === 'FAILED') {
        taskError.value = {
          message: progress.message || '建议生成失败，请稍后重试',
          code: 'TASK_FAILED'
        }
        return progress
      }
      await sleep(intervalMs)
    }
    taskError.value = { message: '建议生成超时，请稍后在清单查看结果', code: 'TASK_TIMEOUT' }
    return task.value as SuggestionTaskProgress
  }

  /** 逐条采纳：成功仅替换该条状态；409 等错误显式提示且不改动本地状态。 */
  async function adopt(id: number): Promise<void> {
    adoptingId.value = id
    adoptError.value = null
    try {
      const updated = await adoptSuggestion(id)
      const current = listState.data.value
      if (current) {
        listState.data.value = {
          stats: current.stats,
          items: current.items.map((item) => (item.id === id ? updated : item))
        }
      }
    } catch (cause) {
      adoptError.value = toAsyncError(cause)
    } finally {
      adoptingId.value = null
    }
  }

  function setFilter(next: Partial<SuggestionFilterState>): void {
    Object.assign(filter, next)
  }

  function resetFilter(): void {
    filter.type = ''
    filter.status = ''
    filter.reportId = null
  }

  async function loadList(): Promise<void> {
    await listState.run()
  }

  return {
    filter,
    stats,
    items,
    loading: listState.loading,
    empty: listState.empty,
    error: listState.error,
    estimate,
    estimating,
    estimateError,
    task,
    generating,
    taskError,
    adoptingId,
    adoptError,
    preCheck,
    generate,
    adopt,
    setFilter,
    resetFilter,
    loadList
  }
})
