import { request } from './http'

/**
 * 数据质量（清洗规则与质量处理台账）API（唯一 HTTP 出口经 api/quality）。
 * Implements: spec.md#REQ-76、AC-94；plan.md#3.2 /api/v1/quality/rules、/api/v1/quality/ledger。
 */

export interface CleanRule {
  ruleCode: string
  ruleName: string
  enabled: boolean
  params: string | null
  updatedBy: string | null
  updatedAt: string | null
}

export interface CleanRuleUpdateCommand {
  ruleCode: string
  enabled: boolean
  params: string | null
}

export interface QualityLedger {
  id: number
  importTaskCode: string
  issueType: string
  recordCount: number
  action: string
  ruleCode: string | null
  handledBy: string
  handledAt: string
}

export interface PageResult<T> {
  records: T[]
  total: number
}

export function fetchCleanRules(): Promise<CleanRule[]> {
  return request<CleanRule[]>({ url: '/quality/rules', method: 'get' })
}

export function updateCleanRule(command: CleanRuleUpdateCommand): Promise<CleanRule> {
  return request<CleanRule>({ url: '/quality/rules', method: 'put', data: command })
}

export function fetchQualityLedger(
  batchId: string,
  page = 1,
  pageSize = 10
): Promise<PageResult<QualityLedger>> {
  return request<PageResult<QualityLedger>>({
    url: '/quality/ledger',
    method: 'get',
    params: { batchId: batchId || undefined, page, pageSize }
  })
}
