import { createMemoryHistory, createRouter, type Router } from 'vue-router'
import { describe, expect, it } from 'vitest'
import { canAccessRoute, ROLES, type PermissionSource } from '../composables/usePermission'
import { createAuthGuard } from './guard'

/**
 * T022/T047：登录守卫与越权拒绝测试。
 * 依据：plan.md#3.1 路由表（角色可见性由前端守卫 + 网关/服务权限点共同控制）；spec.md#AC-74。
 */

function createGuardedRouter(authenticated: boolean, access?: PermissionSource): Router {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: { template: '<div />' }, meta: { public: true } },
      { path: '/dashboard', component: { template: '<div />' } },
      { path: '/import', component: { template: '<div />' } },
      { path: '/courses', component: { template: '<div />' } },
      { path: '/admin', component: { template: '<div />' } }
    ]
  })
  router.beforeEach(
    createAuthGuard(
      () => authenticated,
      access ? (to) => canAccessRoute(to.path, access) : undefined
    )
  )
  return router
}

const TEACHER: PermissionSource = { role: ROLES.TEACHER, permissions: ['资源下载'] }

describe('createAuthGuard', () => {
  it('未登录访问受保护路由 → 跳转登录页并携带 redirect', async () => {
    const router = createGuardedRouter(false)

    await router.push('/admin')

    expect(router.currentRoute.value.path).toBe('/login')
    expect(router.currentRoute.value.query.redirect).toBe('/admin')
  })

  it('已登录访问受保护路由 → 正常进入', async () => {
    const router = createGuardedRouter(true)

    await router.push('/dashboard')

    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('公开路由（登录页）无需登录即可访问', async () => {
    const router = createGuardedRouter(false)

    await router.push('/login')

    expect(router.currentRoute.value.path).toBe('/login')
  })

  it('AC-74 教师越权访问系统管理 → 拒绝并跳转默认落地页', async () => {
    const router = createGuardedRouter(true, TEACHER)

    await router.push('/admin')

    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('AC-74 教师访问数据导入 → 拒绝', async () => {
    const router = createGuardedRouter(true, TEACHER)

    await router.push('/import')

    expect(router.currentRoute.value.path).toBe('/dashboard')
  })

  it('AC-74 教师访问课程体系维护 → 放行', async () => {
    const router = createGuardedRouter(true, TEACHER)

    await router.push('/courses')

    expect(router.currentRoute.value.path).toBe('/courses')
  })
})
