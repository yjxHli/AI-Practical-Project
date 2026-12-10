import { request } from './http'

/**
 * 权限矩阵只读 API（17 项权限点 × 七类角色，无维护入口）。
 * Implements: plan.md#3.2 /api/v1/admin/permission-matrix；spec.md#REQ-63、AC-75。
 */

export interface PermissionRole {
  code: string
  name: string
}

export interface PermissionRow {
  code: string
  label: string
  grants: boolean[]
}

export interface PermissionMatrix {
  roles: PermissionRole[]
  permissions: PermissionRow[]
}

export function fetchPermissionMatrix(): Promise<PermissionMatrix> {
  return request<PermissionMatrix>({ url: '/admin/permission-matrix', method: 'get' })
}
