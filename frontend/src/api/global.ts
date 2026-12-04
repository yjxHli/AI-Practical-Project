import { request } from './http'

/**
 * 全局功能 API：数据更新通知、数据同步状态、岗位/技能/企业检索。
 * 检索由 data-service 直查 MySQL 权威数据（ES 全文索引为后续优化）。
 * Implements: plan.md#3.77.0 /api/v1/global/**；spec.md#REQ-40。
 */

export interface NotificationVO {
  taskCode: string
  status: string
  message: string
  occurredAt: string
}

export interface SyncStatusVO {
  lastUpdatedAt: string
  label: string
}

export type SearchHitType = 'JOB' | 'SKILL' | 'COMPANY'

export interface SearchHitVO {
  type: SearchHitType | string
  title: string
  subtitle: string | null
}

export function fetchNotifications(): Promise<NotificationVO[]> {
  return request<NotificationVO[]>({ url: '/global/notifications', method: 'get' })
}

export function fetchSyncStatus(): Promise<SyncStatusVO> {
  return request<SyncStatusVO>({ url: '/global/data-sync-status', method: 'get' })
}

export function searchGlobal(keyword: string): Promise<SearchHitVO[]> {
  return request<SearchHitVO[]>({
    url: '/global/search',
    method: 'get',
    params: { keyword }
  })
}
