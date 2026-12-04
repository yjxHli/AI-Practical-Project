/**
 * 统一响应契约与 API 错误类型。
 * Implements: plan.md#3.2 统一响应与状态码策略（{code,message,data,traceId}）
 * Implements: plan.md#3.3 异常拦截（Store/Service 统一拦截 API 错误，不向 UI 抛未处理异常）
 */

export interface ApiResult<T> {
  code: string
  message: string
  data: T
  traceId: string
}

/** 前端统一 API 错误：承载后端语义化 code 与链路 traceId，供全局错误面板展示。 */
export class ApiError extends Error {
  constructor(
    readonly code: string,
    message: string,
    readonly httpStatus = 0,
    readonly traceId?: string
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

export function isApiResult(value: unknown): value is ApiResult<unknown> {
  return typeof value === 'object' && value !== null && typeof (value as { code?: unknown }).code === 'string'
}
