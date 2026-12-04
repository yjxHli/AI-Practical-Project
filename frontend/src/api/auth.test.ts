import { AxiosError, type AxiosAdapter, type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { afterEach, describe, expect, it } from 'vitest'
import { http } from './http'
import { login, logout, me } from './auth'
import { TOKEN_STORAGE_KEY } from '../router/guard'
import { ApiError } from '../types/api'

/**
 * T043：前端 auth api 测试。
 * 依据：spec.md#REQ-01、AC-01、AC-02；plan.md#3.3（唯一 HTTP 出口、错误归一）。
 */

const originalAdapter = http.defaults.adapter

interface Captured {
  config?: AxiosRequestConfig
}

function respond(status: number, body: unknown, captured: Captured = {}): AxiosAdapter {
  return async (config): Promise<AxiosResponse> => {
    captured.config = config
    const response: AxiosResponse = { data: body, status, statusText: String(status), headers: {}, config }
    if (status >= 200 && status < 300) {
      return response
    }
    throw new AxiosError(`Request failed with status code ${status}`, String(status), config, {}, response)
  }
}

function useAdapter(adapter: AxiosAdapter): void {
  http.defaults.adapter = adapter
}

afterEach(() => {
  http.defaults.adapter = originalAdapter
  localStorage.clear()
})

describe('auth api', () => {
  it('AC-01 登录成功：POST /auth/login 提交账号密码并解包 {token,user}', async () => {
    const captured: Captured = {}
    useAdapter(
      respond(
        200,
        {
          code: '0',
          message: '操作成功',
          data: {
            token: 'jwt-token',
            user: { role: '数据分析员', permissions: ['数据导入'], dataScope: '专业', city: '南京' }
          },
          traceId: 'trace-login'
        },
        captured
      )
    )

    const result = await login({ account: 'analyst', password: 'secret', rememberMe: true })

    expect(result.token).toBe('jwt-token')
    expect(result.user).toMatchObject({ role: '数据分析员', city: '南京' })
    expect(captured.config?.url).toBe('/auth/login')
    expect(captured.config?.method).toBe('post')
    expect(JSON.parse(String(captured.config?.data))).toEqual({
      account: 'analyst',
      password: 'secret',
      rememberMe: true
    })
  })

  it('AC-02 凭据错误：后端 401 → ApiError 保留语义化 code 与显式文案', async () => {
    useAdapter(
      respond(401, {
        code: 'UNAUTHORIZED',
        message: '账号或密码错误',
        data: null,
        traceId: 'trace-bad-credential'
      })
    )

    const error = await login({ account: 'analyst', password: 'wrong', rememberMe: false }).catch(
      (e: unknown) => e
    )

    expect(error).toBeInstanceOf(ApiError)
    expect(error).toMatchObject({
      code: 'UNAUTHORIZED',
      message: '账号或密码错误',
      httpStatus: 401,
      traceId: 'trace-bad-credential'
    })
  })

  it('退出与当前用户请求自动携带 Bearer token', async () => {
    localStorage.setItem(TOKEN_STORAGE_KEY, 'jwt-token')
    const captured: Captured = {}
    useAdapter(respond(200, { code: '0', message: '操作成功', data: null, traceId: 'trace-logout' }, captured))

    await logout()

    expect(captured.config?.url).toBe('/auth/logout')
    expect(captured.config?.headers?.Authorization).toBe('Bearer jwt-token')

    const meCaptured: Captured = {}
    useAdapter(
      respond(
        200,
        {
          code: '0',
          message: '操作成功',
          data: {
            user: { role: '数据分析员', permissions: ['数据导入'], dataScope: '专业', city: '南京' },
            permissionPoints: ['数据导入']
          },
          traceId: 'trace-me'
        },
        meCaptured
      )
    )

    const result = await me()

    expect(result.user.role).toBe('数据分析员')
    expect(result.permissionPoints).toEqual(['数据导入'])
    expect(meCaptured.config?.url).toBe('/auth/me')
    expect(meCaptured.config?.headers?.Authorization).toBe('Bearer jwt-token')
  })
})
