import { request } from './http'

/**
 * 登录页品牌统计 API（去重口径实时计算，口径与看板一致）。
 * Implements: plan.md#3.2 /api/v1/brand/stats；spec.md#REQ-28、AC-33。
 */

export interface BrandStats {
  jobDemand: number
  skillTags: number
  enterprises: number
  cities: number
  records: number
}

export function fetchBrandStats(): Promise<BrandStats> {
  return request<BrandStats>({ url: '/brand/stats', method: 'get' })
}
