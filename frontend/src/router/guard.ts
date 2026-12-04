import type { RouteLocationNormalized, RouteLocationRaw } from 'vue-router'

/**
 * 登录与越权守卫骨架。
 * Implements: plan.md#3.1 路由表（角色可见性由前端守卫 + 网关/服务权限点共同控制）；spec.md#AC-74。
 */

/** token 存储键：登录成功后写入，登出/停用清空。 */
export const TOKEN_STORAGE_KEY = 'auth_token'

export function isAuthenticated(): boolean {
  return Boolean(localStorage.getItem(TOKEN_STORAGE_KEY))
}

/** 越权访问时的兜底落地页（全部登录角色可见）。 */
export const FORBIDDEN_FALLBACK_PATH = '/dashboard'

export type RouteAccessResolver = (to: RouteLocationNormalized) => boolean

/**
 * 未登录访问受保护路由 → 跳转登录页并保留 redirect；公开路由（meta.public）直接放行；
 * 已登录但角色无权访问 → 拒绝并回到默认落地页。
 */
export function createAuthGuard(
  authenticated: () => boolean = isAuthenticated,
  canAccess?: RouteAccessResolver
) {
  return (to: RouteLocationNormalized): true | RouteLocationRaw => {
    if (to.meta.public === true) {
      return true
    }
    if (!authenticated()) {
      return { path: '/login', query: { redirect: to.fullPath } }
    }
    if (canAccess && !canAccess(to)) {
      return { path: FORBIDDEN_FALLBACK_PATH }
    }
    return true
  }
}
