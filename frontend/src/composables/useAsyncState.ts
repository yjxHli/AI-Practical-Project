import { computed, ref, shallowRef, type Ref, type ShallowRef } from 'vue'
import { ApiError } from '../types/api'

/**
 * 统一加载/空/错误态（loading/data/empty/error 四态）。
 * Implements: plan.md#3.1 加载/空态/错误态统一策略
 * Implements: plan.md#3.3 异常拦截（吸收异常转 error 态，不向 UI 抛未处理异常）
 */

export interface AsyncErrorState {
  message: string
  code: string
  traceId?: string
}

export interface AsyncState<T> {
  loading: Ref<boolean>
  data: ShallowRef<T | null>
  empty: Ref<boolean>
  error: ShallowRef<AsyncErrorState | null>
  run: () => Promise<void>
}

/** 统一把未知异常转为可展示错误态（保留语义化 code 与 traceId）。 */
export function toAsyncError(cause: unknown): AsyncErrorState {
  return cause instanceof ApiError
    ? { message: cause.message, code: cause.code, traceId: cause.traceId }
    : { message: '系统繁忙，请稍后重试', code: 'UNKNOWN_ERROR' }
}

export function useAsyncState<T>(loader: () => Promise<T>): AsyncState<T> {
  const loading = ref(false)
  const data = shallowRef<T | null>(null)
  const error = shallowRef<AsyncErrorState | null>(null)
  const loaded = ref(false)

  const empty = computed(() => {
    if (!loaded.value || error.value !== null) {
      return false
    }
    if (data.value === null || data.value === undefined) {
      return true
    }
    return Array.isArray(data.value) && data.value.length === 0
  })

  async function run(): Promise<void> {
    loading.value = true
    error.value = null
    try {
      data.value = await loader()
    } catch (cause) {
      error.value = toAsyncError(cause)
    } finally {
      loaded.value = true
      loading.value = false
    }
  }

  return { loading, data, empty, error, run }
}
