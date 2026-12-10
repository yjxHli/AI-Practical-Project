import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it } from 'vitest'
import {
  ROLES,
  canAccessRoute,
  hasPermission,
  usePermission,
  visibleNavItems,
  type PermissionSource
} from './usePermission'
import { useAuthStore } from '../stores/auth'

/**
 * T047：前端权限守卫与菜单显隐测试。
 * 依据：spec.md#REQ-63、AC-74；plan.md#3.1 路由表（可见角色）与 /admin 功能区权限点。
 */

function source(role: string, permissions: string[]): PermissionSource {
  return { role, permissions }
}

const TEACHER = source(ROLES.TEACHER, ['资源下载'])

const menuCases: Array<{ role: string; permissions: string[]; expected: string[] }> = [
  {
    role: ROLES.SYS_ADMIN,
    permissions: ['账号管理', '参数配置', '任务调度', '备份恢复', '模型配置', '数据导入', '审计查看', '关键操作复核'],
    expected: ['/dashboard', '/analysis', '/suggestions', '/courses', '/import', '/collect', '/reports', '/params', '/review', '/admin']
  },
  {
    role: ROLES.SEC_ADMIN,
    permissions: ['关键操作复核'],
    expected: ['/dashboard', '/analysis', '/suggestions', '/reports', '/review', '/admin']
  },
  {
    role: ROLES.AUDITOR,
    permissions: ['审计查看', '审计导出'],
    expected: ['/dashboard', '/analysis', '/suggestions', '/reports', '/admin']
  },
  {
    role: ROLES.MAJOR_LEADER,
    permissions: ['建议审阅确认', '报告审阅', '评审意见'],
    expected: ['/dashboard', '/analysis', '/suggestions', '/reports']
  },
  {
    role: ROLES.TEACHER,
    permissions: ['资源下载'],
    expected: ['/dashboard', '/analysis', '/suggestions', '/courses', '/reports']
  },
  {
    role: ROLES.DATA_ANALYST,
    permissions: ['数据导入', '数据质量管理', '标签维护', '标签校正', '报告编制'],
    expected: [
      '/dashboard',
      '/analysis',
      '/suggestions',
      '/courses',
      '/import',
      '/data-quality',
      '/collect',
      '/reports',
      '/admin'
    ]
  }
]

describe('visibleNavItems（六角色菜单）', () => {
  it.each(menuCases)('AC-74 $role 可见菜单与 plan.md#3.1 一致', ({ role, permissions, expected }) => {
    expect(visibleNavItems(source(role, permissions)).map((item) => item.path)).toEqual(expected)
  })

  it('AC-74 教师不可见系统管理与数据导入，可见课程与技能点', () => {
    const paths = visibleNavItems(TEACHER).map((item) => item.path)

    expect(paths).toContain('/courses')
    expect(paths).not.toContain('/admin')
    expect(paths).not.toContain('/import')
  })
})

describe('canAccessRoute（路由越权拒绝）', () => {
  it('AC-74 教师访问系统管理/数据导入/数据质量管理均被拒绝', () => {
    expect(canAccessRoute('/admin', TEACHER)).toBe(false)
    expect(canAccessRoute('/import', TEACHER)).toBe(false)
    expect(canAccessRoute('/data-quality', TEACHER)).toBe(false)
  })

  it('AC-74 教师访问课程与技能点与默认落地页放行', () => {
    expect(canAccessRoute('/courses', TEACHER)).toBe(true)
    expect(canAccessRoute('/dashboard', TEACHER)).toBe(true)
  })

  it('未识别路径不在此处拦截（由路由兜底处理）', () => {
    expect(canAccessRoute('/not-registered', TEACHER)).toBe(true)
  })
})

describe('hasPermission（系统管理功能区按权限点显隐）', () => {
  const sysAdmin = source(ROLES.SYS_ADMIN, ['账号管理', '模型配置', '参数配置', '审计查看', '关键操作复核'])
  const auditor = source(ROLES.AUDITOR, ['审计查看', '审计导出'])
  const analyst = source(ROLES.DATA_ANALYST, ['数据导入', '标签维护', '标签校正', '报告编制'])

  it('账号管理/模型配置/参数配置仅系统管理员等被授权角色可见', () => {
    expect(hasPermission(sysAdmin, '账号管理')).toBe(true)
    expect(hasPermission(sysAdmin, '模型配置')).toBe(true)
    expect(hasPermission(sysAdmin, '参数配置')).toBe(true)
    expect(hasPermission(auditor, '账号管理')).toBe(false)
    expect(hasPermission(analyst, '模型配置')).toBe(false)
  })

  it('技能标签体系维护按标签维护权限点对数据分析员可见', () => {
    expect(hasPermission(analyst, '标签维护')).toBe(true)
    expect(hasPermission(sysAdmin, '标签维护')).toBe(false)
  })

  it('审计日志按审计查看权限点对审计员与系统管理员可见', () => {
    expect(hasPermission(auditor, '审计查看')).toBe(true)
    expect(hasPermission(sysAdmin, '审计查看')).toBe(true)
    expect(hasPermission(analyst, '审计查看')).toBe(false)
  })
})

describe('usePermission（读取当前登录态）', () => {
  beforeEach(() => {
    setActivePinia(createPinia())
    localStorage.clear()
  })

  it('按当前用户角色与权限点计算菜单与功能区可见性', () => {
    const store = useAuthStore()
    store.user = { role: ROLES.TEACHER, permissions: ['资源下载'], dataScope: '全校', city: '南京' }
    store.token = 'jwt-token'

    const permission = usePermission()

    expect(permission.role.value).toBe(ROLES.TEACHER)
    expect(permission.can('账号管理')).toBe(false)
    expect(permission.can('资源下载')).toBe(true)
    expect(permission.visibleNav.value.map((item) => item.path)).toEqual([
      '/dashboard',
      '/analysis',
      '/suggestions',
      '/courses',
      '/reports'
    ])
  })
})
