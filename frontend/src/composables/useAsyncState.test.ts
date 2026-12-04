import { describe, expect, it } from 'vitest'
import { useAsyncState } from './useAsyncState'
import { ApiError } from '../types/api'

/**
 * T020：useAsyncState 四态（loading/data/empty/error）测试。
 * 依据：plan.md#3.1「加载/空态/错误态统一策略」、plan.md#3.3「异常拦截」。
 */

function deferred<T>() {
  let resolve!: (value: T) => void
  let reject!: (reason: unknown) => void
  const promise = new Promise<T>((res, rej) => {
    resolve = res
    reject = rej
  })
  return { promise, resolve, reject }
}

describe('useAsyncState', () => {
  it('request 进行中 loading=true，完成后收敛为 data 态', async () => {
    const task = deferred<number[]>()
    const state = useAsyncState(() => task.promise)

    const pending = state.run()
    expect(state.loading.value).toBe(true)

    task.resolve([1, 2])
    await pending

    expect(state.loading.value).toBe(false)
    expect(state.data.value).toEqual([1, 2])
    expect(state.empty.value).toBe(false)
    expect(state.error.value).toBeNull()
  })

  it('空数组结果 → empty=true（空态与错误态互斥）', async () => {
    const state = useAsyncState(async () => [] as string[])

    await state.run()

    expect(state.empty.value).toBe(true)
    expect(state.error.value).toBeNull()
  })

  it('null 结果 → empty=true', async () => {
    const state = useAsyncState(async () => null)

    await state.run()

    expect(state.empty.value).toBe(true)
  })

  it('异常被吸收为 error 态，不向 UI 抛出未处理异常', async () => {
    const state = useAsyncState(async () => {
      throw new ApiError('SERVICE_UNAVAILABLE', '依赖服务暂不可用，请稍后重试', 503, 'trace-503')
    })

    await expect(state.run()).resolves.toBeUndefined()

    expect(state.loading.value).toBe(false)
    expect(state.error.value).toMatchObject({
      message: '依赖服务暂不可用，请稍后重试',
      code: 'SERVICE_UNAVAILABLE',
      traceId: 'trace-503'
    })
    expect(state.empty.value).toBe(false)
  })

  it('重新加载清除上一次 error', async () => {
    let shouldFail = true
    const state = useAsyncState(async () => {
      if (shouldFail) {
        throw new ApiError('INTERNAL_ERROR', '系统繁忙，请稍后重试', 500)
      }
      return ['ok']
    })

    await state.run()
    expect(state.error.value).not.toBeNull()

    shouldFail = false
    await state.run()

    expect(state.error.value).toBeNull()
    expect(state.data.value).toEqual(['ok'])
  })
})
