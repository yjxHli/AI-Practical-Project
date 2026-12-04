import { download } from './http'

/**
 * 报告导出 API：报告库指定报告、看板统计、专业调整建议，统一返回文件流 Blob。
 * Implements: spec.md#REQ-73、AC-89~91；plan.md#3.2 导出路由、#3.3 唯一 HTTP 出口。
 */

export type ExportFormat = 'pdf' | 'excel'

export interface DashboardExportCommand {
  periodType: string
  periodValue: string
  region?: string
  industry?: string
  jobFamily?: string
  format: ExportFormat
}

export interface SuggestionExportCommand {
  reportId?: number
  type?: string
  status?: string
  format: ExportFormat
}

/** 报告库指定报告导出：GET /reports/{id}/export?format=。 */
export function downloadReportExport(id: number, format: ExportFormat): Promise<Blob> {
  return download({ url: `/reports/${id}/export`, method: 'get', params: { format } })
}

/** 看板统计报告导出：POST /dashboard/export。 */
export function exportDashboard(command: DashboardExportCommand): Promise<Blob> {
  return download({ url: '/dashboard/export', method: 'post', data: command })
}

/** 专业调整建议报告导出：POST /suggestions/export。 */
export function exportSuggestions(command: SuggestionExportCommand): Promise<Blob> {
  return download({ url: '/suggestions/export', method: 'post', data: command })
}
