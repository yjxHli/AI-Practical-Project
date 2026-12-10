import { request } from './http'

/**
 * 账号管理 API（系统管理员权限点；关键操作提交复核后生效）。
 * Implements: plan.md#3.2 /api/v1/admin/accounts 系列（v3.21.1 复核口径）；
 * spec.md#REQ-02、REQ-74、AC-65、AC-73、AC-92。
 */

export type AccountStatus = 'ACTIVE' | 'DISABLED'

export interface AccountVO {
  id: number
  accountName: string
  name: string
  employeeNo: string
  department: string
  city: string
  roleCode: string
  roleName: string
  dataScope: string
  permissionNote: string
  status: AccountStatus
  lastLoginAt: string | null
}

export interface AccountPage {
  records: AccountVO[]
  total: number
  size: number
  current: number
}

export interface RoleCountVO {
  roleCode: string
  roleName: string
  count: number
}

export interface AccountLoginVO {
  id: number
  name: string
  accountName: string
  lastLoginAt: string | null
}

/** 账号概览（总数/今日在线/角色分布/各账号最近登录）。 */
export interface AccountOverviewVO {
  totalAccounts: number
  onlineToday: number
  roleDistribution: RoleCountVO[]
  recentLogins: AccountLoginVO[]
}

export interface AccountCreateCommand {
  name: string
  accountName: string
  password: string
  employeeNo: string
  department: string
  city: string
  roleCode: string
  dataScope: string
  permissionNote: string
}

export interface AccountUpdateCommand {
  name: string
  employeeNo: string
  department: string
  city: string
  roleCode: string
  dataScope: string
  permissionNote: string
}

/** 关键操作提交复核后的返回（待复核，尚未生效）。 */
export interface ApprovalSubmitted {
  approvalId: number
}

export function isApprovalSubmitted(value: unknown): value is ApprovalSubmitted {
  return (
    typeof value === 'object' &&
    value !== null &&
    typeof (value as { approvalId?: unknown }).approvalId === 'number'
  )
}

/** 七类角色（与后端 RoleCode 编码一致，含超级管理员）。 */
export const ROLE_OPTIONS: Array<{ code: string; name: string }> = [
  { code: 'SYS_ADMIN', name: '系统管理员' },
  { code: 'SEC_ADMIN', name: '安全管理员' },
  { code: 'AUDITOR', name: '审计员' },
  { code: 'MAJOR_LEADER', name: '专业负责人' },
  { code: 'TEACHER', name: '教师' },
  { code: 'DATA_ANALYST', name: '数据分析员' },
  { code: 'SUPER_ADMIN', name: '超级管理员' }
]

/** 数据范围三项（与后端 DataScope 编码一致，v2.23）。 */
export const DATA_SCOPE_OPTIONS: Array<{ code: string; name: string }> = [
  { code: 'SCHOOL', name: '全校' },
  { code: 'READONLY', name: '只读汇总' },
  { code: 'ALL', name: '全系统' }
]

export interface AccountQuery {
  page: number
  size: number
  keyword?: string
  roleCode?: string
  status?: AccountStatus
}

export function fetchAccounts(query: AccountQuery): Promise<AccountPage> {
  return request<AccountPage>({ url: '/admin/accounts', method: 'get', params: query })
}

/** 账号概览统计（总数/今日在线/角色分布，角色分布合计=账号总数）。 */
export function fetchAccountOverview(): Promise<AccountOverviewVO> {
  return request<AccountOverviewVO>({ url: '/admin/accounts/overview', method: 'get' })
}

/** 创建账号立即生效启用（AC-65/AC-73：无待审批），返回新建账号视图。 */
export function createAccount(command: AccountCreateCommand): Promise<AccountVO> {
  return request<AccountVO>({ url: '/admin/accounts', method: 'post', data: command })
}

/** 维护账号：角色或数据范围变更返回复核单，其余资料变更直接返回账号视图。 */
export function updateAccount(
  id: number,
  command: AccountUpdateCommand
): Promise<AccountVO | ApprovalSubmitted> {
  return request<AccountVO | ApprovalSubmitted>({
    url: `/admin/accounts/${id}`,
    method: 'put',
    data: command
  })
}

/** 启用直接生效（返回 null）；停用返回复核单，通过后立即禁止访问并清除会话。 */
export function changeAccountStatus(
  id: number,
  status: AccountStatus
): Promise<ApprovalSubmitted | null> {
  return request<ApprovalSubmitted | null>({
    url: `/admin/accounts/${id}/status`,
    method: 'put',
    data: { status }
  })
}

/** 密码重置属关键操作：返回复核单，通过后需重新登录。 */
export function resetAccountPassword(id: number, newPassword: string): Promise<ApprovalSubmitted> {
  return request<ApprovalSubmitted>({
    url: `/admin/accounts/${id}/password-reset`,
    method: 'put',
    data: { newPassword }
  })
}

/** 强制下线：直接生效，JWT 入黑名单。 */
export function forceLogoutAccount(id: number): Promise<void> {
  return request<void>({ url: `/admin/accounts/${id}/force-logout`, method: 'post' })
}
