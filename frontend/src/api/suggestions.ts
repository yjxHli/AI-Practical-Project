import { request } from './http'

/**
 * 专业调整建议 API：生成预估/发起/进度轮询、清单筛选、依据、调整窗口与影响评估、采纳。
 * Implements: spec.md#REQ-19、REQ-21、REQ-47~50；plan.md#3.2 /api/v1/suggestions/**、#3.3 唯一 HTTP 出口。
 */

/**
 * 建议分析依据周期：季度、年度、近四个季度合并（滚动 4 季，spec.md#REQ-19）。
 */
export type SuggestionPeriodType = 'QUARTER' | 'YEAR' | 'RECENT_4_QUARTERS'

/** 建议范围代码：专业方向/课程内容/知识技能点（REQ-19）。 */
export type SuggestionScope = 'DIRECTION' | 'COURSE_CONTENT' | 'SKILL_POINT'

export type SuggestionTaskStatus = 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED'

export interface SuggestionGenCommand {
  academicYear: string
  versionNo: string
  periodType: SuggestionPeriodType
  periodValue: string
  scopes: SuggestionScope[]
  remark: string
}

/** 生成前预估：预计条数/耗时（秒）/样本量。 */
export interface SuggestionEstimate {
  estimatedCount: number
  estimatedDurationSeconds: number
  sampleSize: number
}

export interface SuggestionTaskAccepted {
  taskId: string
}

/** 异步任务进度（NFR-04：完成/失败显式）。 */
export interface SuggestionTaskProgress {
  taskId: string
  status: SuggestionTaskStatus
  progressPercent: number
  message: string
  createdAt: string
}

/** 建议条目：type/status 为后端中文展示值；id 用于采纳定位。 */
export interface SuggestionItem {
  id: number
  adjNo: string
  type: string
  priority: string
  description: string
  dataTags: string[]
  source: string
  confidence: number | null
  status: string
  owner: string
  targetGrade: string
  impact: string
  version: number
}

/** 统计卡为全量口径，不受 Tab/状态筛选影响（AC-47）。 */
export interface SuggestionStats {
  total: number
  directionCount: number
  courseContentCount: number
  skillPointCount: number
  highPriorityCount: number
  directionNewCount: number
  directionOptimizeCount: number
  courseNewCount: number
  courseRefactorCount: number
}

export interface SuggestionList {
  stats: SuggestionStats
  items: SuggestionItem[]
}

/** 清单筛选：类型/状态代码与关联报告，缺省=全部。 */
export interface SuggestionQuery {
  type?: string
  status?: string
  reportId?: number
}

export interface SuggestionEvidence {
  adjNo: string
  description: string
  accordingTo: string[]
  dataTags: string[]
  confidence: number | null
}

/** 评审阶段：状态由系统内审批动作驱动（C-11，2026-12-08 修订）。 */
export interface ReviewStage {
  stageOrder: number
  reviewLevel: string
  reviewStatus: string
  reviewTime: string | null
  owner: string | null
  pendingCount: number | null
  reviewOpinion: string | null
  operator: string | null
}

/** 评审动作：通过 / 驳回（驳回须填写意见）。 */
export type ReviewAction = 'APPROVE' | 'REJECT'

export interface ReviewCommand {
  stageOrder: number
  action: ReviewAction
  opinion: string
}

export interface AdjustmentWindow {
  windowName: string
  startDate: string
  endDate: string
  currentStage: string
  stages: ReviewStage[]
}

export interface AdjustmentWindowStartCommand {
  windowName: string
  startDate?: string
  endDate?: string
}

/** 调整影响评估：学生/教师数无数据来源时为 null（不伪造）。 */
export interface AdjustmentImpact {
  courseSystemId: number
  academicYear: string
  versionNo: string
  affectedCourseCount: number
  coveredStudentCount: number | null
  participatingTeacherCount: number | null
  newResourceCount: number
  skillPointAlignmentPercent: number | null
  resourceCompletenessPercent: number | null
  summaryPath: string
}

function listParams(query: SuggestionQuery): Record<string, string> {
  const params: Record<string, string> = {}
  if (query.type) {
    params.type = query.type
  }
  if (query.status) {
    params.status = query.status
  }
  if (query.reportId) {
    params.reportId = String(query.reportId)
  }
  return params
}

/** 生成前预估：POST /suggestions/pre-check。 */
export function preCheckSuggestion(command: SuggestionGenCommand): Promise<SuggestionEstimate> {
  return request<SuggestionEstimate>({ url: '/suggestions/pre-check', method: 'post', data: command })
}

/** 发起异步生成：POST /suggestions/generate。 */
export function generateSuggestions(command: SuggestionGenCommand): Promise<SuggestionTaskAccepted> {
  return request<SuggestionTaskAccepted>({ url: '/suggestions/generate', method: 'post', data: command })
}

/** 轮询生成进度：GET /suggestions/tasks/{taskId}。 */
export function fetchSuggestionTask(taskId: string): Promise<SuggestionTaskProgress> {
  return request<SuggestionTaskProgress>({ url: `/suggestions/tasks/${taskId}`, method: 'get' })
}

/** 建议清单：GET /suggestions?type&status。 */
export function fetchSuggestions(query: SuggestionQuery = {}): Promise<SuggestionList> {
  return request<SuggestionList>({ url: '/suggestions', method: 'get', params: listParams(query) })
}

/** 采纳建议：POST /suggestions/{id}/adopt（仅改状态，INV-05）。 */
export function adoptSuggestion(id: number): Promise<SuggestionItem> {
  return request<SuggestionItem>({ url: `/suggestions/${id}/adopt`, method: 'post' })
}

/** 查看依据：GET /suggestions/{id}/evidence。 */
export function fetchSuggestionEvidence(id: number): Promise<SuggestionEvidence> {
  return request<SuggestionEvidence>({ url: `/suggestions/${id}/evidence`, method: 'get' })
}

/** 调整窗口与评审进度：GET /suggestions/adjustment-window。 */
export function fetchAdjustmentWindow(): Promise<AdjustmentWindow> {
  return request<AdjustmentWindow>({ url: '/suggestions/adjustment-window', method: 'get' })
}

/** 当前评审阶段通过/驳回：POST /suggestions/adjustment-window/review。 */
export function submitWindowReview(command: ReviewCommand): Promise<AdjustmentWindow> {
  return request<AdjustmentWindow>({
    url: '/suggestions/adjustment-window/review',
    method: 'post',
    data: command
  })
}

/** 重新发起调整建议评审：POST /suggestions/adjustment-window/restart。 */
export function restartAdjustmentWindow(): Promise<AdjustmentWindow> {
  return request<AdjustmentWindow>({
    url: '/suggestions/adjustment-window/restart',
    method: 'post'
  })
}

/** 发起新的评审主题：POST /suggestions/adjustment-window/start。 */
export function startAdjustmentWindow(
  command: AdjustmentWindowStartCommand
): Promise<AdjustmentWindow> {
  return request<AdjustmentWindow>({
    url: '/suggestions/adjustment-window/start',
    method: 'post',
    data: command
  })
}

/** 调整影响评估：GET /suggestions/impact。 */
export function fetchAdjustmentImpact(): Promise<AdjustmentImpact> {
  return request<AdjustmentImpact>({ url: '/suggestions/impact', method: 'get' })
}
