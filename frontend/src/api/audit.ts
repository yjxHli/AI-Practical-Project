import { download, request } from './http'

/**
 * 审计查询与报表导出 API（只读，无修改/删除入口）。
 * Implements: plan.md#3.2 /api/v1/audit/**；spec.md#REQ-24、REQ-25、AC-30、AC-66。
 */

export interface AuditLogVO {
  id: number
  accountId: number | null
  employeeNo: string | null
  accountName: string | null
  operateTime: string
  operateContent: string | null
  requestPath: string | null
  traceId: string | null
}

export interface LoginRecordVO {
  id: number
  accountName: string | null
  employeeNo: string | null
  loginResult: string | null
  clientInfo: string | null
  operateTime: string
  operateContent: string | null
  traceId: string | null
}

export interface AuditPage<T> {
  records: T[]
  total: number
  size: number
  current: number
}

export type AuditReportType = 'OPERATION' | 'LOGIN'

export interface AuditExportCommand {
  type: AuditReportType
  range: number
}

export function fetchOperationLogs(
  keyword: string | undefined,
  page = 1,
  size = 10
): Promise<AuditPage<AuditLogVO>> {
  return request<AuditPage<AuditLogVO>>({
    url: '/audit/logs',
    method: 'get',
    params: { keyword, page, size }
  })
}

export function fetchLoginRecords(
  keyword: string | undefined,
  page = 1,
  size = 10
): Promise<AuditPage<LoginRecordVO>> {
  return request<AuditPage<LoginRecordVO>>({
    url: '/audit/login-records',
    method: 'get',
    params: { keyword, page, size }
  })
}

/** 导出审计报表（CSV 文件流，时间范围 1~90 天）。 */
export function exportAuditReport(command: AuditExportCommand): Promise<Blob> {
  return download({ url: '/audit/reports/export', method: 'post', data: command })
}
