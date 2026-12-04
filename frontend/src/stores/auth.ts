import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import type { Router } from 'vue-router'
import { login as loginApi, logout as logoutApi, type LoginCommand, type LoginResult, type UserView } from '../api/auth'
import { TOKEN_STORAGE_KEY } from '../router/guard'

/**
 * 认证会话 Store：token 与用户权限态，登录成功后持久化，401/登出清空。
 * Implements: spec.md#REQ-01、AC-01、AC-02；plan.md#3.1 Store 职责（不写业务规则）、#3.3 异常拦截。
 */

/** 全部登录角色的默认落地页（plan.md#3.1 路由表：产业数据看板）。 */
export const DEFAULT_ROUTE = '/dashboard'

const USER_STORAGE_KEY = 'auth_user'

function readStoredUser(): UserView | null {
  const raw = localStorage.getItem(USER_STORAGE_KEY)
  if (!raw) {
    return null
  }
  try {
    return JSON.parse(raw) as UserView
  } catch {
    // 持久化数据损坏时显式丢弃，避免带错误权限态进入系统（重新登录即可恢复）。
    localStorage.removeItem(USER_STORAGE_KEY)
    return null
  }
}

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_STORAGE_KEY) ?? '')
  const user = ref<UserView | null>(readStoredUser())

  const isAuthenticated = computed(() => token.value.length > 0)
  const permissions = computed(() => user.value?.permissions ?? [])

  function clearSession(): void {
    token.value = ''
    user.value = null
    localStorage.removeItem(TOKEN_STORAGE_KEY)
    localStorage.removeItem(USER_STORAGE_KEY)
  }

  function setSession(result: LoginResult): void {
    token.value = result.token
    user.value = result.user
    localStorage.setItem(TOKEN_STORAGE_KEY, result.token)
    localStorage.setItem(USER_STORAGE_KEY, JSON.stringify(result.user))
  }

  /** 登录成功返回角色默认落地页；失败由 ApiError 显式抛出，不建立会话。 */
  async function login(command: LoginCommand): Promise<string> {
    const result = await loginApi(command)
    setSession(result)
    return DEFAULT_ROUTE
  }

  /** 退出登录：无论接口是否成功都清空本地会话，接口错误仍显式抛出。 */
  async function logout(): Promise<void> {
    try {
      if (token.value) {
        await logoutApi()
      }
    } finally {
      clearSession()
    }
  }

  return { token, user, isAuthenticated, permissions, login, logout, clearSession }
})

/**
 * 全局 401 处理：清空会话并跳转登录页（保留 redirect）；登录页等公开路由不重复跳转。
 * 由应用入口通过 setUnauthorizedHandler 装配到 HTTP 拦截器。
 */
export async function handleUnauthorized(router: Router): Promise<void> {
  useAuthStore().clearSession()
  const current = router.currentRoute.value
  if (current.meta.public === true) {
    return
  }
  await router.push({ path: '/login', query: { redirect: current.fullPath } })
}
