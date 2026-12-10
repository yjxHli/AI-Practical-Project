import { download, request } from './http'
import type {
  AiCollabCard,
  ChangeRate,
  DashboardFilter,
  EnterpriseCoverageCard,
  JobDemandCard,
  PeriodType
} from './dashboard'
import type { SuggestionItem } from './suggestions'

/**
 * 岗位与技能分析 API：4 KPI、岗位需求结构、技能热度趋势、技能-岗位关联、引擎信息与导出、洞察转建议。
 * Implements: spec.md#REQ-39、REQ-41~46、AC-40~46；plan.md#3.2 /api/v1/analysis/**、#3.3 唯一 HTTP 出口。
 */

export type AnalysisFilter = DashboardFilter

/** 岗位结构下钻条件：紧缺阈值、岗位名称、技能标签（仅作用于明细）。 */
export interface JobStructureQuery extends DashboardFilter {
  scarcityThreshold?: number | null
  jobName?: string | null
  skillTagId?: number | null
}

/** 技能标签热度 KPI。 */
export interface SkillHeatKpi {
  avgHeatIndex: number | null
  risingTagCount: number
  fallingTagCount: number
  distinctTagCount: number
}

export interface JobCategoryKpi {
  totalCategoryCount: number
  newCategoryCount: number
  labelingInProgress?: boolean
}

/** 平均招聘周期（天）：发布日期至导入时间的近似值；无样本时为 null。 */
export interface RecruitCycleKpi {
  averageDays: number | null
}

/** 课程技能覆盖率：命中课程技能点的已打标岗位 ÷ 已打标岗位；不可计算时 note 说明原因。 */
export interface CourseCoverageKpi {
  coveragePercent: number | null
  coveredJobCount: number
  labeledJobCount: number
  note: string | null
  labelingInProgress?: boolean
}

/** 人才供需比：岗位需求量 ÷ 周期内人才供给人数；供给缺失时 computable=false。 */
export interface SupplyDemandKpi {
  computable: boolean
  ratio: number | null
  demandCount: number
  supplyCount: number
  note: string | null
}

export interface AnalysisKpi {
  jobDemand: JobDemandCard
  skillHeat: SkillHeatKpi
  aiCollab: AiCollabCard
  enterpriseCoverage: EnterpriseCoverageCard
  jobCategory: JobCategoryKpi
  recruitCycle: RecruitCycleKpi
  courseCoverage: CourseCoverageKpi
  supplyDemand: SupplyDemandKpi
  effectiveSampleCount: number
  sampleNote: string
}

export interface QuarterJobPoint {
  label: string
  jobCount: number
  avgSalary: number | null
}

export interface CityShare {
  city: string
  jobCount: number
  sharePercent: number | null
}

export interface CityDistribution {
  topCities: CityShare[]
  highestDemandCity: string | null
  highestGrowthCity: string | null
  highestGrowthPercent: number | null
  highestSalaryCity: string | null
  highestSalary: number | null
}

/** 核心技能标签引用：tagId 用于技能下钻，tagName 用于展示。 */
export interface CoreSkillTag {
  tagId: number | null
  tagName: string
}

export interface JobStructureItem {
  jobName: string
  demandCount: number
  yoy: ChangeRate
  avgSalary: number | null
  coreSkills: string[]
  coreSkillTags: CoreSkillTag[]
  scarcityIndex: number | null
  scarcityStatus: string
}

export interface JobStructure {
  combo: { quarters: QuarterJobPoint[] }
  cityDistribution: CityDistribution
  jobs: JobStructureItem[]
  dataScopeLabel: string
}

export interface SkillQuarterPoint {
  label: string
  heatIndex: number | null
}

export interface SkillSeries {
  tagId: number | null
  tagName: string
  points: SkillQuarterPoint[]
}

export interface SkillTrendSummary {
  avgHeatIndex: number | null
  risingTagCount: number
  fallingTagCount: number
  distinctTagCount: number
}

export interface SkillDetail {
  tagId: number | null
  tagName: string
  heatIndex: number | null
  yoy: number | null
  isNew?: boolean
  relatedJobCount: number
  mainJobs: string[]
  courseCoverage: string | null
  updateHint: string | null
}

export interface SkillTrend {
  series: SkillSeries[]
  summary: SkillTrendSummary
  details: SkillDetail[]
  dataScopeLabel: string
}

/** 新兴技能预警项：增长率为同比/模型估计值，预警级别按增长率分档。 */
export interface AiInsightEmergingSkill {
  skillName: string
  growthPct: number | null
  warningLevel: string
  heatIndex: number | null
}

/** 技能热度变化项。 */
export interface AiInsightSkillChange {
  skillName: string
  growthPct: number | null
  heatIndex: number | null
}

/** 看板/分析页 AI 洞察：摘要、新兴技能预警、置信度与技能热度变化。 */
export interface AiInsight {
  periodLabel: string
  status: string
  message: string | null
  summary: string | null
  totalJobs: number
  skillTagTotal: number
  newSkillCount: number
  emergingSkills: AiInsightEmergingSkill[]
  confidencePct: number | null
  confidenceBenchmarkGapPp: number | null
  skillChanges: AiInsightSkillChange[]
}

export function fetchAiInsight(filter: DashboardFilter): Promise<AiInsight> {
  return request<AiInsight>({ url: '/analysis/ai-insight', method: 'get', params: filter })
}

export interface MatrixSkillRef {
  tagId: number | null
  tagName: string
}

export interface MatrixRow {
  tagId: number | null
  tagName: string
  values: number[]
}

/** id 为洞察编号（PAIR-x-y/COURSE-技能名/WEAK-n），用于转建议。 */
export interface MatrixInsight {
  id: string
  type: string
  title: string
  content: string
}

export interface AbilityCombination {
  tagId1: number | null
  tagId2: number | null
  combination: string
  mainJobs: string[]
  association: number | null
  jobCoveragePercent: number | null
  level: string
  suggestion: string
}

export interface SkillJobMatrix {
  skills: MatrixSkillRef[]
  jobs: string[]
  rows: MatrixRow[]
  insights: MatrixInsight[]
  combinations: AbilityCombination[]
  dataScopeLabel: string
}

export interface EngineInfo {
  modelVersion: string | null
  sampleCount: number | null
  status: string
}

export type AnalysisExportType = 'ANALYSIS_SET' | 'JOB_DETAILS' | 'SKILL_LIST'

export interface AnalysisExportCommand {
  type: AnalysisExportType
  periodType: PeriodType
  periodValue: string
  region: string
  industry: string
  jobFamily: string
}

/** 空筛选维度不下发，避免后端把空字符串当作有效筛选项。 */
export function analysisParams(filter: AnalysisFilter): Record<string, string> {
  const params: Record<string, string> = {
    periodType: filter.periodType,
    periodValue: filter.periodValue
  }
  if (filter.region) {
    params.region = filter.region
  }
  if (filter.industry) {
    params.industry = filter.industry
  }
  if (filter.jobFamily) {
    params.jobFamily = filter.jobFamily
  }
  return params
}

export function jobStructureParams(query: JobStructureQuery): Record<string, string> {
  const params = analysisParams(query)
  if (query.scarcityThreshold !== null && query.scarcityThreshold !== undefined) {
    params.scarcityThreshold = String(query.scarcityThreshold)
  }
  if (query.jobName) {
    params.jobName = query.jobName
  }
  if (query.skillTagId !== null && query.skillTagId !== undefined) {
    params.skillTagId = String(query.skillTagId)
  }
  return params
}

/** 缺失百分比显式“无法计算”，不显示 0%。 */
export function percentText(value: number | null | undefined): string {
  return value === null || value === undefined ? '无法计算' : `${value.toFixed(1)}%`
}

/** 缺失数量显式“无数据”，不伪造 0。 */
export function countText(value: number | null | undefined): string {
  return value === null || value === undefined ? '无数据' : String(value)
}

/** 分析页 4 KPI：GET /analysis/kpi。 */
export function fetchAnalysisKpi(filter: AnalysisFilter): Promise<AnalysisKpi> {
  return request<AnalysisKpi>({ url: '/analysis/kpi', method: 'get', params: analysisParams(filter) })
}

/** 岗位需求结构：GET /analysis/job-structure（支持紧缺阈值与岗位/技能下钻）。 */
export function fetchJobStructure(query: JobStructureQuery): Promise<JobStructure> {
  return request<JobStructure>({
    url: '/analysis/job-structure',
    method: 'get',
    params: jobStructureParams(query)
  })
}

/** 技能热度趋势：GET /analysis/skill-trend。 */
export function fetchSkillTrend(filter: AnalysisFilter): Promise<SkillTrend> {
  return request<SkillTrend>({
    url: '/analysis/skill-trend',
    method: 'get',
    params: analysisParams(filter)
  })
}

/** 技能-岗位关联：GET /analysis/skill-job-matrix。 */
export function fetchSkillJobMatrix(filter: AnalysisFilter): Promise<SkillJobMatrix> {
  return request<SkillJobMatrix>({
    url: '/analysis/skill-job-matrix',
    method: 'get',
    params: analysisParams(filter)
  })
}

/** 分析引擎信息：GET /analysis/engine-info。 */
export function fetchEngineInfo(): Promise<EngineInfo> {
  return request<EngineInfo>({ url: '/analysis/engine-info', method: 'get' })
}

/** 导出分析集/岗位明细/技能清单：POST /analysis/exports，返回 xlsx 文件流。 */
export function exportAnalysis(command: AnalysisExportCommand): Promise<Blob> {
  return download({ url: '/analysis/exports', method: 'post', data: command })
}

/** 关联洞察转建议：POST /analysis/insights/{id}/to-suggestion。 */
export function convertInsightToSuggestion(id: string): Promise<SuggestionItem> {
  return request<SuggestionItem>({
    url: `/analysis/insights/${encodeURIComponent(id)}/to-suggestion`,
    method: 'post'
  })
}
