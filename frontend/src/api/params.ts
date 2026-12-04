import { request } from './http'

/**
 * 参数配置 API（Nacos 配置可视化维护；变更先提交复核，通过后发布即生效）。
 * Implements: plan.md#3.2 /api/v1/admin/params、#1.4 AD-17；spec.md#REQ-63、REQ-74、AC-75、AC-92。
 */

export interface ParamVO {
  key: string
  value: string
  description: string
}

export interface ParamUpdateCommand {
  value: string
  description?: string | null
}

/** 关键操作提交复核后的返回（待复核，尚未生效）。 */
export interface ApprovalSubmitted {
  approvalId: number
}

export function fetchParams(): Promise<ParamVO[]> {
  return request<ParamVO[]>({ url: '/admin/params', method: 'get' })
}

export function submitParamUpdate(
  key: string,
  command: ParamUpdateCommand
): Promise<ApprovalSubmitted> {
  return request<ApprovalSubmitted>({
    url: `/admin/params/${encodeURIComponent(key)}`,
    method: 'put',
    data: command
  })
}
