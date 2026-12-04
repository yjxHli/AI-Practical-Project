import { createPinia, setActivePinia } from 'pinia'
import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { login as loginApi, logout as logoutApi } from '../api/auth'
import { TOKEN_STORAGE_KEY } from '../router/guard'
import { ApiError } from '../types/api'
import { handleUnauthorized, useAuthStore } from './auth'

/**
 * T043：前端 auth store 测试。
 * 依据：spec.md#REQ-01、AC-01、AC-02；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

vi.mock('../api/auth', () => ({
  login: vi.fn(),
  logout: vi.fn(),
  me: vi.fn()
}))

const loginMock = vi.mocked(loginApi)
const logoutMock = vi.mocked(logoutApi)

const SESSION = {
  token: 'jwt-token',
  user: { role: '数据分析员', permissions: ['数据导入', '数据质量管理'], dataScope: '专业', city: '南京' }
}

function createTestRouter(): Router {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: { template: '<div />' }, meta: { public: true } },
      { path: '/dashboard', component: { template: '<div />' } },
      { path: '/admin', component: { template: '<div />' } }
    ]
  })
}

beforeEach(() => {
  setActivePinia(createPinia())
  localStorage.clear()
  vi.clearAllMocks()
})

describe('auth store', () => {
  it('AC-01 登录成功：token 与用户权限态入 Pinia 并持久化，落地角色默认页', async () => {
    loginMock.mockResolvedValue(SESSION)
    const store = useAuthStore()

    const landing = await store.login({ account: 'analyst', password: 'secret', rememberMe: true })

    expect(landing).toBe('/dashboard')
    expect(store.isAuthenticated).toBe(true)
    expect(store.token).toBe('jwt-token')
    expect(store.permissions).toEqual(['数据导入', '数据质量管理'])
    expect(store.user?.role).toBe('数据分析员')
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBe('jwt-token')
  })

  it('AC-02 凭据错误：显式抛出后端文案且不建立会话', async () => {
    loginMock.mockRejectedValue(new ApiError('UNAUTHORIZED', '账号或密码错误', 401, 'trace-bad'))
    const store = useAuthStore()

    await expect(store.login({ account: 'analyst', password: 'wrong', rememberMe: false })).rejects.toBeInstanceOf(
      ApiError
    )

    expect(store.isAuthenticated).toBe(false)
    expect(store.user).toBeNull()
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
  })

  it('401 拦截：清除会话并跳转登录页且保留 redirect', async () => {
    loginMock.mockResolvedValue(SESSION)
    const store = useAuthStore()
    await store.login({ account: 'analyst', password: 'secret', rememberMe: false })

    const router = createTestRouter()
    await router.push('/admin')
    await handleUnauthorized(router)

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/admin')
    expect(store.isAuthenticated).toBe(false)
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
  })

  it('登出清态：调用退出接口后清空 token 与用户态', async () => {
    loginMock.mockResolvedValue(SESSION)
    logoutMock.mockResolvedValue(undefined)
    const store = useAuthStore()
    await store.login({ account: 'analyst', password: 'secret', rememberMe: false })

    await store.logout()

    expect(logoutMock).toHaveBeenCalledOnce()
    expect(store.token).toBe('')
    expect(store.user).toBeNull()
    expect(store.isAuthenticated).toBe(false)
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
  })

  it('登出接口失败仍清空本地会话，并将错误显式抛出', async () => {
    loginMock.mockResolvedValue(SESSION)
    logoutMock.mockRejectedValue(new ApiError('NETWORK_ERROR', '网络连接异常，请检查网络后重试', 0))
    const store = useAuthStore()
    await store.login({ account: 'analyst', password: 'secret', rememberMe: false })

    await expect(store.logout()).rejects.toBeInstanceOf(ApiError)

    expect(store.isAuthenticated).toBe(false)
    expect(localStorage.getItem(TOKEN_STORAGE_KEY)).toBeNull()
  })
})
