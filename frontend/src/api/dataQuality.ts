import { request } from './http'

/**
 * 数据质量管理 API：按记录 ID 维护（编辑/删除/重复标记/岗位族校正/溯源核对）。
 * Implements: spec.md#REQ-57、AC-59、REQ-11、AC-13；plan.md#3.2 /api/v1/data/records/**。
 */

export interface RecordUpdateCommand {
  companyName: string
  jobName: string
  workLocation: string
  publishDate: string
  industry: string
  salary: string
  jobText: string
  educationRequirement: string
  workExperience: string
}

/** 溯源三要素；历史缺失字段由后端显式返回“未提供”。 */
export interface RecordTraceability {
  recordId: number
  sourceChannel: string
  collectedAt: string
  sourceUrl: string
}

export function fetchRecordTraceability(id: number): Promise<RecordTraceability> {
  return request<RecordTraceability>({
    url: `/data/records/${id}/traceability`,
    method: 'get'
  })
}

export function updateDataRecord(id: number, command: RecordUpdateCommand): Promise<void> {
  return request<void>({ url: `/data/records/${id}`, method: 'put', data: command })
}

export function deleteDataRecord(id: number): Promise<void> {
  return request<void>({ url: `/data/records/${id}`, method: 'delete' })
}

/** duplicate=true 重新标记重复；false 取消重复标记（取消后重新进入统计）。 */
export function updateDuplicateFlag(id: number, duplicate: boolean): Promise<void> {
  return request<void>({
    url: `/data/records/${id}/duplicate-flag`,
    method: 'put',
    data: { duplicate }
  })
}

/** 岗位族人工校正：固定四类编码 SOFTWARE_RD/DATA_AI/TEST_OPS/PRODUCT_DESIGN。 */
export function correctJobFamily(id: number, jobFamily: string): Promise<void> {
  return request<void>({
    url: `/data/records/${id}/job-family`,
    method: 'put',
    data: { jobFamily }
  })
}

/** 数据质量概览：待处理/重复/缺失/未匹配、规则启停、本周处置与留痕率。 */
export interface QualityOverview {
  pendingCount: number
  duplicateCount: number
  missingCount: number
  unmatchedCount: number
  ruleTotal: number
  ruleEnabled: number
  ruleDisabled: number
  weeklyHandledCount: number
  traceRatePercent: number | null
}

/** 问题记录：issueType 为 DUPLICATE/MISSING/UNMATCHED。 */
export interface QualityIssue {
  id: number
  jobName: string
  companyName: string
  sourceChannel: string | null
  publishDate: string
  issueType: string
}

export interface CleanRule {
  ruleCode: string
  ruleName: string
  enabled: boolean
  params: string | null
  updatedBy: string | null
  updatedAt: string | null
}

export interface QualityLedgerItem {
  id: number
  importTaskCode: string
  issueType: string
  recordCount: number
  action: string
  ruleCode: string | null
  handledBy: string | null
  handledAt: string
}

export function fetchQualityOverview(): Promise<QualityOverview> {
  return request<QualityOverview>({ url: '/quality/overview', method: 'get' })
}

export function fetchQualityIssues(): Promise<QualityIssue[]> {
  return request<QualityIssue[]>({ url: '/quality/issues', method: 'get' })
}

export function fetchCleanRules(): Promise<CleanRule[]> {
  return request<CleanRule[]>({ url: '/quality/rules', method: 'get' })
}

export function updateCleanRule(ruleCode: string, enabled: boolean): Promise<CleanRule> {
  return request<CleanRule>({
    url: '/quality/rules',
    method: 'put',
    data: { ruleCode, enabled }
  })
}

export function fetchQualityLedger(pageSize = 5): Promise<{ records: QualityLedgerItem[] }> {
  return request<{ records: QualityLedgerItem[] }>({
    url: '/quality/ledger',
    method: 'get',
    params: { page: 1, pageSize }
  })
}
