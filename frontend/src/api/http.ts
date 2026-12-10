import axios, {
  type AxiosError,
  type AxiosInstance,
  type AxiosRequestConfig,
  type AxiosResponse
} from 'axios'
import { ApiError, isApiResult, type ApiResult } from '../types/api'
import { TOKEN_STORAGE_KEY } from '../router/guard'

/**
 * 前端唯一 HTTP 出口（api/ 基座）。
 * Implements: plan.md#3.3 环境与配置（baseURL 走 VITE_API_BASE，统一 /api/v1 经网关）
 * Implements: plan.md#3.3 异常拦截（响应统一转 Result，4xx/5xx 转用户级文案 + traceId）
 * Implements: plan.md#3.2 统一响应与状态码策略（429 限流、503 下游不可用有专门文案）
 */

const STATUS_FALLBACK_MESSAGE: Record<number, string> = {
  400: '请求参数不合法，请检查后重试',
  401: '未登录或登录已失效，请重新登录',
  403: '无权限执行该操作',
  404: '资源不存在',
  409: '数据并发冲突，请刷新后重试',
  413: '文件超出大小限制',
  500: '系统繁忙，请稍后重试',
  503: '依赖服务暂不可用，请稍后重试'
}

const STATUS_CODE: Record<number, string> = {
  400: 'PARAM_INVALID',
  401: 'UNAUTHORIZED',
  403: 'FORBIDDEN',
  404: 'NOT_FOUND',
  409: 'CONFLICT',
  413: 'PAYLOAD_TOO_LARGE',
  429: 'TOO_MANY_REQUESTS',
  500: 'INTERNAL_ERROR',
  503: 'SERVICE_UNAVAILABLE'
}

/** 限流与下游不可用使用固定用户级文案，避免暴露内部细节。 */
const FIXED_STATUS_MESSAGE: Record<number, string> = {
  429: '请求过于频繁，请稍后重试',
  503: '依赖服务暂不可用，请稍后重试'
}

const apiBase = (import.meta.env.VITE_API_BASE as string | undefined) ?? '/api/v1'

export const http: AxiosInstance = axios.create({
  baseURL: apiBase,
  timeout: 30000
})

let unauthorizedHandler: (() => void) | null = null

/** 注册全局 401 处理（清会话并跳登录页），由应用入口装配。 */
export function setUnauthorizedHandler(handler: (() => void) | null): void {
  unauthorizedHandler = handler
}

/** 已登录请求统一携带 Bearer token（登录页无 token 时不加头）。 */
http.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_STORAGE_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

function readTraceId(body: unknown, response?: AxiosResponse): string | undefined {
  if (isApiResult(body) && body.traceId) {
    return body.traceId
  }
  const headerTraceId = response?.headers?.['x-trace-id']
  return typeof headerTraceId === 'string' && headerTraceId.length > 0 ? headerTraceId : undefined
}

function toApiError(error: AxiosError): ApiError {
  const response = error.response
  if (!response) {
    return new ApiError('NETWORK_ERROR', '网络连接异常，请检查网络后重试', 0)
  }

  const { status } = response
  const body = response.data
  const traceId = readTraceId(body, response)
  const code = isApiResult(body) ? body.code : (STATUS_CODE[status] ?? `HTTP_${status}`)
  const message =
    FIXED_STATUS_MESSAGE[status] ??
    (isApiResult(body) && body.message ? body.message : (STATUS_FALLBACK_MESSAGE[status] ?? '请求失败，请稍后重试'))

  return new ApiError(code, message, status, traceId)
}

http.interceptors.response.use(
  (response: AxiosResponse): any => {
    if (response.config.responseType === 'blob') {
      return response
    }
    if (!isApiResult(response.data)) {
      throw new ApiError(
        'INVALID_RESPONSE',
        '响应格式异常，请联系管理员',
        response.status,
        readTraceId(response.data, response)
      )
    }
    return response.data
  },
  (error: AxiosError) => {
    if (error.response?.status === 401) {
      unauthorizedHandler?.()
    }
    return Promise.reject(toApiError(error))
  }
)

/** 解包统一响应：code!="0" 显式抛 ApiError；成功返回 data。 */
export function unwrap<T>(result: ApiResult<T>): T {
  if (result.code !== '0') {
    throw new ApiError(result.code, result.message || '请求失败，请稍后重试', 200, result.traceId)
  }
  return result.data
}

/** 业务请求入口：返回 Result.data，错误统一为 ApiError。 */
export async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const result = (await http.request(config)) as unknown as ApiResult<T>
  return unwrap(result)
}

/** 文件下载入口：返回 Blob；非 2xx 仍走统一错误归一。 */
export async function download(config: AxiosRequestConfig): Promise<Blob> {
  const response = (await http.request({ ...config, responseType: 'blob' })) as unknown as AxiosResponse<Blob>
  return response.data
}
