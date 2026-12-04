import { AxiosError, type AxiosAdapter, type AxiosResponse } from 'axios'
import { describe, expect, it } from 'vitest'
import { http, request } from './http'
import { ApiError } from '../types/api'

/**
 * T020：前端 API 基座测试。
 * 依据：plan.md#3.3「异常拦截」「错误反馈」「环境与配置」；plan.md#3.2 统一响应与状态码策略。
 */

function respond(status: number, body: unknown, headers: Record<string, string> = {}): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    const response: AxiosResponse = { data: body, status, statusText: String(status), headers, config }
    if (status >= 200 && status < 300) {
      return response
    }
    // 与 axios 内置适配器一致：非 2xx 走 reject（自定义 adapter 需自行按状态码失败）
    throw new AxiosError(`Request failed with status code ${status}`, String(status), config, {}, response)
  }
}

function failureAdapter(): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    throw new AxiosError('Network Error', 'ERR_NETWORK', config)
  }
}

describe('api base', () => {
  it('baseURL 统一走 VITE_API_BASE（/api/v1，经网关）', () => {
    expect(http.defaults.baseURL).toBe('/api/v1')
  })

  it('2xx 统一转 Result：成功返回 data', async () => {
    const adapter = respond(200, {
      code: '0',
      message: '操作成功',
      data: { total: 3 },
      traceId: 'trace-ok'
    })

    await expect(request<{ total: number }>({ url: '/brand/stats', adapter })).resolves.toEqual({ total: 3 })
  })

  it('HTTP 200 业务失败（code!=0）→ 显式 ApiError，保留语义化 code/message/traceId', async () => {
    const adapter = respond(200, {
      code: 'DUPLICATE_COMPANY',
      message: '企业名称已存在',
      data: null,
      traceId: 'trace-biz'
    })

    const error = await request({ url: '/admin/accounts', method: 'post', adapter }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ code: 'DUPLICATE_COMPANY', message: '企业名称已存在', traceId: 'trace-biz' })
  })

  it('响应体非 Result 结构 → INVALID_RESPONSE（失败显式，不静默当成功）', async () => {
    const adapter = respond(200, 'ok')

    const error = await request({ url: '/global/notifications', adapter }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ code: 'INVALID_RESPONSE', httpStatus: 200 })
  })

  const statusCases: Array<{
    status: number
    code: string
    bodyMessage: string
    expectedMessage: string
  }> = [
    { status: 400, code: 'PARAM_INVALID', bodyMessage: '参数不合法', expectedMessage: '参数不合法' },
    { status: 401, code: 'UNAUTHORIZED', bodyMessage: '未登录或登录已失效', expectedMessage: '未登录或登录已失效' },
    { status: 403, code: 'FORBIDDEN', bodyMessage: '无权限执行该操作', expectedMessage: '无权限执行该操作' },
    { status: 404, code: 'NOT_FOUND', bodyMessage: '资源不存在', expectedMessage: '资源不存在' },
    { status: 409, code: 'CONFLICT', bodyMessage: '数据并发冲突，请刷新后重试', expectedMessage: '数据并发冲突，请刷新后重试' },
    { status: 413, code: 'PAYLOAD_TOO_LARGE', bodyMessage: '文件超出大小限制', expectedMessage: '文件超出大小限制' },
    { status: 429, code: 'TOO_MANY_REQUESTS', bodyMessage: '网关限流', expectedMessage: '请求过于频繁，请稍后重试' },
    { status: 500, code: 'INTERNAL_ERROR', bodyMessage: '', expectedMessage: '系统繁忙，请稍后重试' },
    { status: 503, code: 'SERVICE_UNAVAILABLE', bodyMessage: '下游服务不可用', expectedMessage: '依赖服务暂不可用，请稍后重试' }
  ]

  it.each(statusCases)(
    'HTTP $status → 用户级文案「$expectedMessage」且保留 traceId',
    async ({ status, code, bodyMessage, expectedMessage }) => {
      const adapter = respond(status, { code, message: bodyMessage, data: null, traceId: `trace-${status}` })

      const error = await request({ url: '/dashboard/job-demand', adapter }).catch((e: unknown) => e)

      expect(error).toBeInstanceOf(ApiError)
      expect(error).toMatchObject({ code, httpStatus: status, message: expectedMessage, traceId: `trace-${status}` })
    }
  )

  it('响应体缺失 traceId 时回退读取网关注入的 X-Trace-Id 响应头', async () => {
    const adapter = respond(500, { code: 'INTERNAL_ERROR', message: '', data: null }, { 'x-trace-id': 'trace-header' })

    const error = await request({ url: '/dashboard/job-demand', adapter }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ traceId: 'trace-header' })
  })

  it('网络不通（无响应）→ NETWORK_ERROR，不静默吞错', async () => {
    const error = await request({ url: '/dashboard/job-demand', adapter: failureAdapter() }).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({ code: 'NETWORK_ERROR', httpStatus: 0 })
  })
})
