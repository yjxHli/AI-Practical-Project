import { computed } from 'vue'
import { NAV_ITEMS, type NavItem } from '../router/navigation'
import { useAuthStore } from '../stores/auth'

/**
 * 前端权限判断：菜单按角色显隐，系统管理功能区按权限点显隐。
 * Implements: spec.md#REQ-63、AC-74；plan.md#3.1 路由表可见角色与 /admin 功能区权限点。
 */

/** 七类角色显示名（与后端 RoleCode.displayName 一致，含超级管理员）。 */
export const ROLES = {
  SYS_ADMIN: '系统管理员',
  SEC_ADMIN: '安全管理员',
  AUDITOR: '审计员',
  MAJOR_LEADER: '专业负责人',
  TEACHER: '教师',
  DATA_ANALYST: '数据分析员',
  SUPER_ADMIN: '超级管理员'
} as const

export interface PermissionSource {
  role: string | null | undefined
  permissions: readonly string[]
}

const ALL_ROLES = Object.values(ROLES)

/** 页面 → 可见角色（plan.md#3.1 路由表；/suggestions、/reports 全部登录角色可查看）。 */
const ROUTE_ROLES: Record<string, readonly string[]> = {
  '/dashboard': ALL_ROLES,
  '/analysis': ALL_ROLES,
  '/import': [ROLES.SYS_ADMIN, ROLES.DATA_ANALYST],
  '/data-quality': [ROLES.DATA_ANALYST],
  '/collect': [ROLES.SYS_ADMIN, ROLES.DATA_ANALYST],
  '/params': [ROLES.SYS_ADMIN],
  '/review': [ROLES.SYS_ADMIN, ROLES.SEC_ADMIN],
  '/admin': [ROLES.SYS_ADMIN, ROLES.SEC_ADMIN, ROLES.AUDITOR, ROLES.DATA_ANALYST],
  '/courses': [ROLES.SYS_ADMIN, ROLES.TEACHER, ROLES.DATA_ANALYST],
  '/suggestions': ALL_ROLES,
  '/reports': ALL_ROLES
}

/** 路由是否对当前角色可见；未列入规则的路径交由路由兜底处理。 */
export function canAccessRoute(path: string, source: PermissionSource): boolean {
  // 超级管理员可查看全部页面与功能（2026-12-04 用户裁决）。
  if (source.role === ROLES.SUPER_ADMIN) {
    return true
  }
  const allowedRoles = ROUTE_ROLES[path]
  if (!allowedRoles) {
    return true
  }
  return source.role != null && allowedRoles.includes(source.role)
}

/** 是否被授予某权限点（系统管理功能区显隐依据）。 */
export function hasPermission(source: PermissionSource, permission: string): boolean {
  return source.permissions.includes(permission)
}

/** 当前角色可见的左侧导航菜单（保持路由表声明顺序）。 */
export function visibleNavItems(source: PermissionSource): NavItem[] {
  return NAV_ITEMS.filter((item) => canAccessRoute(item.path, source))
}

/** 组件内使用：读取当前登录态并计算菜单/功能区可见性。 */
export function usePermission() {
  const auth = useAuthStore()
  const role = computed(() => auth.user?.role ?? null)
  const permissions = computed(() => auth.permissions)
  const source = computed<PermissionSource>(() => ({ role: role.value, permissions: permissions.value }))

  const visibleNav = computed(() => visibleNavItems(source.value))

  return {
    role,
    permissions,
    visibleNav,
    can: (permission: string): boolean => hasPermission(source.value, permission),
    canAccess: (path: string): boolean => canAccessRoute(path, source.value)
  }
}
