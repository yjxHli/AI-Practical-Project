import { request } from './http'

/**
 * 模型配置 API：模型接入列表/新增/修改/启停、路由策略、配额与预警、调用量（已用 token）。
 * 回显不含 API Key（保存后不可再查看）。
 * Implements: spec.md#REQ-67~69、AC-69~71；plan.md#3.2 /api/v1/admin/models/**、#3.3 唯一 HTTP 出口。
 */

export type ModelAccessType = 'API' | 'LOCAL'

/** 模型回显：不含 Key/密文。 */
export interface ModelItem {
  modelId: number
  modelName: string
  provider: string
  accessType: string
  baseUrl: string
  status: string
  statusLabel: string
  remark: string | null
}

export interface ModelCommand {
  modelName: string
  provider: string
  accessType: ModelAccessType
  baseUrl: string
  apiKey?: string
  remark?: string
}

export type ModelStatusAction = 'ENABLE' | 'DISABLE'

/** 路由策略：主备模型、触发条件（连续失败/超时/错误率）与启停。 */
export interface RoutePolicy {
  primaryModelId: number | null
  backupModelId: number | null
  consecutiveFailures: number | null
  timeoutMillis: number | null
  errorRatePct: number | null
  enabled: boolean
  activeModelId: number | null
}

export interface RoutePolicyCommand {
  primaryModelId: number | null
  backupModelId: number | null
  consecutiveFailures: number | null
  timeoutMillis: number | null
  errorRatePct: number | null
  enabled: boolean
}

/** 配额：本周期配额/已用量（调用量）、预警阈值与通知方式。 */
export interface ModelQuotaInfo {
  modelId: number
  quotaMonth: string
  monthlyTokenQuota: number | null
  usedTokens: number | null
  alertThresholdPct: number | null
  notifyMethod: string | null
}

export interface ModelQuotaCommand {
  monthlyTokenQuota: number | null
  alertThresholdPct: number | null
  notifyMethod: string
}

/** 模型连通性测试结果：成功/失败均显式返回耗时与诊断信息。 */
export interface ModelConnectionTest {
  modelId: number
  success: boolean
  latencyMs: number
  message: string
}

export function fetchModels(): Promise<ModelItem[]> {
  return request<ModelItem[]>({ url: '/admin/models', method: 'get' })
}

export function createModel(command: ModelCommand): Promise<ModelItem> {
  return request<ModelItem>({ url: '/admin/models', method: 'post', data: command })
}

export function updateModel(modelId: number, command: ModelCommand): Promise<ModelItem> {
  return request<ModelItem>({ url: `/admin/models/${modelId}`, method: 'put', data: command })
}

/** 删除模型：后端一并删除其配额配置，调用日志保留。 */
export function deleteModel(modelId: number): Promise<void> {
  return request<void>({ url: `/admin/models/${modelId}`, method: 'delete' })
}

export function changeModelStatus(
  modelId: number,
  action: ModelStatusAction
): Promise<void> {
  return request<void>({
    url: `/admin/models/${modelId}/status`,
    method: 'put',
    data: { action }
  })
}

/** 在模型配置页发起一次真实最小调用，验证 Base URL / API Key 是否可用。 */
export function testModelConnection(modelId: number): Promise<ModelConnectionTest> {
  return request<ModelConnectionTest>({
    url: `/admin/models/${modelId}/test-connection`,
    method: 'post'
  })
}

export function fetchRoutePolicy(): Promise<RoutePolicy> {
  return request<RoutePolicy>({ url: '/admin/models/route-policy', method: 'get' })
}

export function saveRoutePolicy(command: RoutePolicyCommand): Promise<RoutePolicy> {
  return request<RoutePolicy>({ url: '/admin/models/route-policy', method: 'put', data: command })
}

export function fetchModelQuota(modelId: number): Promise<ModelQuotaInfo> {
  return request<ModelQuotaInfo>({ url: `/admin/models/${modelId}/quota`, method: 'get' })
}

export function saveModelQuota(
  modelId: number,
  command: ModelQuotaCommand
): Promise<ModelQuotaInfo> {
  return request<ModelQuotaInfo>({
    url: `/admin/models/${modelId}/quota`,
    method: 'put',
    data: command
  })
}
