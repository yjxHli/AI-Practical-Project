import { request } from './http'

/**
 * 报告与成果 API：报告编制/报告库/在线阅读、年度统计、近三年成效、评审进度与专家意见、成果台账。
 * Implements: spec.md#REQ-26、REQ-58~62；plan.md#3.2 /api/v1/reports/**、/api/v1/achievements、#3.3 唯一 HTTP 出口。
 */

export type ReportFormat = 'PDF' | 'EXCEL'
export type ReportVersionTag = 'BRIEFING' | 'PUBLIC'
export type ReportSourceType = 'TEMPLATE' | 'UPLOAD'
export type ReportTemplateType = 'ANNUAL' | 'QUARTER_ANALYSIS' | 'SUGGESTION' | 'WHITEPAPER'
export type ReportStatus = 'PUBLISHED' | 'REVIEWING' | 'ARCHIVED'

/** 报告列表条目（状态/版本为后端中文展示值）。 */
export interface ReportItem {
  id: number
  reportCode: string
  reportName: string
  format: string
  status: string
  statusLabel: string
  versionTag: string
  versionLabel: string
  summary: string | null
  coverPeriod: string | null
  pageCount: number | null
  fileSize: number | null
  createdAt: string
}

export interface ReportPage {
  records: ReportItem[]
  total: number
}

/** 报告编制命令：模板生成只需模板类型/年度；上传归档需文件名与 Base64 内容。 */
export interface ReportCommand {
  reportName: string
  format: ReportFormat
  versionTag: ReportVersionTag
  summary?: string
  coverPeriod?: string
  pageCount?: number
  sourceType: ReportSourceType
  templateType?: ReportTemplateType
  year?: number
  fileName?: string
  fileContentBase64?: string
  /** 报告编制时手动关联的专业调整建议 id（可多选）。 */
  suggestionIds?: number[]
}

/** 在线阅读：封面/目录/摘要/指标卡。 */
export interface ReportDetail extends ReportItem {
  cover: {
    title: string
    period: string | null
    version: string
    generatedAt: string
  }
  catalog: string[]
  metricCards: Array<{ label: string; value: string }>
}

/** 比率卡：percent 为百分比数值，分母 0 时为 null（不伪造）。 */
export interface RatioCard {
  percent: number | null
  numerator: number
  denominator: number
}

export interface KeyConclusion {
  conclusion: string
  supportMetric: string
  jumpRef: string
}

export interface AnnualStats {
  year: number
  suggestionExecution: RatioCard
  courseUpdateCompletion: RatioCard
  practiceProject: {
    yearlyCompleted: number | null
    cumulative: number | null
    resourceCompletenessPercent: number | null
  }
  conclusions: KeyConclusion[]
}

export interface ThreeYearPoint {
  year: number
  updatedCourseCount: number | null
  newPracticeProjectCount: number | null
  skillPointCoveragePercent: number | null
}

export interface ThreeYearStats {
  startYear: number
  endYear: number
  years: ThreeYearPoint[]
  totals: {
    updatedCourseCount: number
    newPracticeProjectCount: number
    skillPointCoveragePercent: number | null
  }
}

export interface ReviewStage {
  reportReviewStage: string
  reviewStatus: string
  reviewTime: string | null
  reviewer: string | null
  opinion: string | null
}

export interface ReviewProgress {
  expertCount: number | null
  opinionDeadline: string | null
  viewed: boolean
  stages: ReviewStage[]
}

export interface ReviewOpinion {
  expertName: string
  opinionText: string
  recordedAt: string
}

export interface ReviewOpinionCommand {
  expertName: string
  opinionText: string
}

export interface AchievementItem {
  category: string
  categoryLabel: string
  achievementName: string
  yearlyCompleted: number | null
  cumulative: number | null
  responsibleOrg: string | null
  progressPct: number | null
  achStatus: string | null
}

/** 报告库列表：GET /reports?status=。 */
export function fetchReports(status?: string): Promise<ReportPage> {
  return request<ReportPage>({
    url: '/reports',
    method: 'get',
    params: status ? { status } : undefined
  })
}

/** 编制报告：POST /reports（模板生成或上传归档）。 */
export function createReport(command: ReportCommand): Promise<ReportItem> {
  return request<ReportItem>({ url: '/reports', method: 'post', data: command })
}

/** 在线阅读：GET /reports/{id}。 */
export function fetchReportDetail(id: number): Promise<ReportDetail> {
  return request<ReportDetail>({ url: `/reports/${id}`, method: 'get' })
}

/** 年度统计卡与关键结论：GET /reports/annual-stats。 */
export function fetchAnnualStats(year: number): Promise<AnnualStats> {
  return request<AnnualStats>({ url: '/reports/annual-stats', method: 'get', params: { year } })
}

/** 生成/重新生成年度关键结论：POST /reports/annual-conclusions/generate。 */
export function generateAnnualConclusions(year: number): Promise<KeyConclusion[]> {
  return request<KeyConclusion[]>({
    url: '/reports/annual-conclusions/generate',
    method: 'post',
    data: { year }
  })
}

/** 近三年建设成效：GET /reports/three-year。 */
export function fetchThreeYear(): Promise<ThreeYearStats> {
  return request<ThreeYearStats>({ url: '/reports/three-year', method: 'get' })
}

/** 评审与发布进度：GET /reports/{id}/review-progress。 */
export function fetchReviewProgress(id: number): Promise<ReviewProgress> {
  return request<ReviewProgress>({ url: `/reports/${id}/review-progress`, method: 'get' })
}

export type ReportReviewAction = 'APPROVE' | 'REJECT'

export interface ReportReviewCommand {
  action: ReportReviewAction
  opinion: string
}

/** 当前报告评审阶段通过/驳回：POST /reports/{id}/review。 */
export function submitReportReview(
  id: number,
  command: ReportReviewCommand
): Promise<ReviewProgress> {
  return request<ReviewProgress>({
    url: `/reports/${id}/review`,
    method: 'post',
    data: command
  })
}

/** 发起报告评审：POST /reports/{id}/review/initiate（为历史报告补初始化，幂等）。 */
export function initiateReportReview(id: number): Promise<ReviewProgress> {
  return request<ReviewProgress>({
    url: `/reports/${id}/review/initiate`,
    method: 'post'
  })
}

/** 专家评审意见：GET /reports/{id}/review-opinions。 */
export function fetchReviewOpinions(id: number): Promise<ReviewOpinion[]> {
  return request<ReviewOpinion[]>({ url: `/reports/${id}/review-opinions`, method: 'get' })
}

/** 录入专家意见：POST /reports/{id}/review-opinions。 */
export function addReviewOpinion(
  id: number,
  command: ReviewOpinionCommand
): Promise<ReviewOpinion> {
  return request<ReviewOpinion>({ url: `/reports/${id}/review-opinions`, method: 'post', data: command })
}

/** 年度建设成果台账：GET /achievements?year=。 */
export function fetchAchievements(year: number): Promise<AchievementItem[]> {
  return request<AchievementItem[]>({ url: '/achievements', method: 'get', params: { year } })
}
