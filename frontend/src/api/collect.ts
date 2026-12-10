import { request } from './http'

/**
 * 采集任务与手工补录 API（唯一 HTTP 出口经 api/collect）。
 * Implements: spec.md#REQ-75、AC-93、AC-95；plan.md#3.2 /api/v1/collect-tasks、/api/v1/records/manual。
 */

export interface CollectTask {
  id: number
  taskName: string
  sourceChannel: string
  sourceType: string
  targetUrl: string | null
  frequency: string
  incremental: boolean
  enabled: boolean
  createdBy: string | null
}

export interface CollectTaskCommand {
  taskName: string
  sourceChannel: string
  sourceType: string
  targetUrl: string | null
  frequency: string
  incremental: boolean
  enabled: boolean
}

export interface CollectExecution {
  taskCode: string
  collectStatus: string
  fetchedBytes: number | null
  totalRecords: number | null
  errorMessage: string | null
  createdAt: string
}

export interface CollectRunResult {
  runId: number | null
}

export interface ManualRecordCommand {
  companyName: string
  jobName: string
  workLocation: string
  publishDate: string
  sourceChannel: string
  sourceUrl: string
  industry?: string | null
  salary?: string | null
  jobText?: string | null
}

export interface ManualRecord {
  id: number
  taskId: number | null
  companyName: string
  jobName: string
  workCity: string
  publishDate: string
  industryCategory: string | null
  sourceChannel: string
  collectedAt: string
  sourceUrl: string
}

export interface CollectStats {
  enabledTaskCount: number
  todayExecutionCount: number
  manualRecordCount: number
}

export function fetchCollectTasks(): Promise<CollectTask[]> {
  return request<CollectTask[]>({ url: '/collect-tasks', method: 'get' })
}

/** 采集页统计卡：启用任务数 / 今日执行次数 / 补录记录数。 */
export function fetchCollectStats(): Promise<CollectStats> {
  return request<CollectStats>({ url: '/collect-tasks/stats', method: 'get' })
}

export function createCollectTask(command: CollectTaskCommand): Promise<CollectTask> {
  return request<CollectTask>({ url: '/collect-tasks', method: 'post', data: command })
}

export function updateCollectTask(id: number, command: CollectTaskCommand): Promise<CollectTask> {
  return request<CollectTask>({ url: `/collect-tasks/${id}`, method: 'put', data: command })
}

export function deleteCollectTask(id: number): Promise<void> {
  return request<void>({ url: `/collect-tasks/${id}`, method: 'delete' })
}

export function fetchCollectExecutions(id: number): Promise<CollectExecution[]> {
  return request<CollectExecution[]>({ url: `/collect-tasks/${id}/executions`, method: 'get' })
}

export function runCollectTask(id: number): Promise<CollectRunResult> {
  return request<CollectRunResult>({ url: `/collect-tasks/${id}/run`, method: 'post' })
}

export function createManualRecord(command: ManualRecordCommand): Promise<ManualRecord> {
  return request<ManualRecord>({ url: '/records/manual', method: 'post', data: command })
}
