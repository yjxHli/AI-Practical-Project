import { request } from './http'

/**
 * 关键操作复核 API（复核点权限；复核人≠提交人由服务端强校验）。
 * Implements: plan.md#3.2 /api/v1/admin/approvals；spec.md#REQ-74、AC-92。
 */

export type ApprovalStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface ApprovalVO {
  approvalId: number
  operationType: string
  operationTypeName: string | null
  payload: string | null
  submitterId: number | null
  reviewerId: number | null
  status: string
  statusName: string | null
  reviewComment: string | null
  createdAt: string
  reviewedAt: string | null
}

export interface ApprovalPage {
  records: ApprovalVO[]
  total: number
  size: number
  current: number
}

export interface ApprovalSubmitCommand {
  operationType: string
  payload: Record<string, unknown>
}

export interface ApprovalSubmitted {
  approvalId: number
}

/** 复核单列表：status 为空表示全部。 */
export function fetchApprovals(
  status?: ApprovalStatus | '',
  page = 1,
  size = 10
): Promise<ApprovalPage> {
  return request<ApprovalPage>({
    url: '/admin/approvals',
    method: 'get',
    params: { status: status || undefined, page, size }
  })
}

/** 复核通过：备注可选。 */
export function approveApproval(id: number, comment?: string): Promise<void> {
  return request<void>({
    url: `/admin/approvals/${id}/approve`,
    method: 'post',
    data: { comment }
  })
}

/** 复核驳回：驳回原因必填（AC-92）。 */
export function rejectApproval(id: number, comment: string): Promise<void> {
  return request<void>({
    url: `/admin/approvals/${id}/reject`,
    method: 'post',
    data: { comment }
  })
}
