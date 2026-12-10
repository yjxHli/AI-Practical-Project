import { download, request } from './http'

/**
 * 导入分片上传 API（唯一 HTTP 出口经 api/imports）。
 * Implements: plan.md#3.2 /api/v1/imports/upload/**；spec.md#REQ-03、NFR-07、AC-86。
 */

export interface UploadInitCommand {
  fileName: string
  fileSize: number
  md5: string
}

export interface UploadInitResult {
  uploadId: string
  chunkSize: number
}

export interface UploadStatusResult {
  uploadedSeqs: number[]
}

export interface CompanyIndustryCandidate {
  companyName: string
  industry: string | null
  confirmed: boolean
}

export interface ImportTaskResult {
  id: number
  taskCode: string
  fileName: string
  fileSizeBytes: number
  totalRecords: number
  status: string
  companyIndustries: CompanyIndustryCandidate[]
}

export function initUpload(command: UploadInitCommand): Promise<UploadInitResult> {
  return request<UploadInitResult>({ url: '/imports/upload/init', method: 'post', data: command })
}

export function uploadChunk(
  uploadId: string,
  seq: number,
  chunk: Blob
): Promise<UploadStatusResult> {
  const form = new FormData()
  form.append('uploadId', uploadId)
  form.append('seq', String(seq))
  form.append('file', chunk)
  return request<UploadStatusResult>({ url: '/imports/upload/chunk', method: 'put', data: form })
}

export function fetchUploadStatus(uploadId: string): Promise<UploadStatusResult> {
  return request<UploadStatusResult>({ url: `/imports/upload/${uploadId}/status`, method: 'get' })
}

export function completeUpload(uploadId: string): Promise<ImportTaskResult> {
  return request<ImportTaskResult>({ url: `/imports/upload/${uploadId}/complete`, method: 'post' })
}

/** 字段映射视图（置信度/来源/待确认 + 企业行业匹配结果）。 */
export interface MappingRule {
  sourceCol: string
  targetField: string | null
  confidence: number | null
  source: string
  suggestion: string | null
  needConfirm: boolean
}

export interface CompanyIndustryView {
  companyName: string
  matchedIndustry: string | null
  needConfirm: boolean
}

export interface MappingView {
  taskCode: string
  fileName: string
  fileSizeBytes: number | null
  totalRecords: number | null
  headers: string[]
  firstRow: string[]
  rules: MappingRule[]
  companyIndustries: CompanyIndustryView[]
}

export interface MappingConfirmRule {
  sourceCol: string
  targetField: string
  confirmed: boolean
}

export interface MappingConfirmIndustry {
  companyName: string
  industry: string
  confirmed: boolean
}

export interface MappingConfirmCommand {
  rules: MappingConfirmRule[]
  companyIndustries: MappingConfirmIndustry[]
}

export interface ImportFieldDict {
  field: string
  label: string
}

export interface ImportSpec {
  supportedFormats: string[]
  formatNote: string
  requiredFields: string[]
  fieldDictionary: ImportFieldDict[]
  industryRule: string
  skillRule: string
  compliance: string
}

export function fetchMapping(taskId: number): Promise<MappingView> {
  return request<MappingView>({ url: `/imports/tasks/${taskId}/mapping`, method: 'get' })
}

export function automatchMapping(taskId: number): Promise<MappingView> {
  return request<MappingView>({ url: `/imports/tasks/${taskId}/mapping/automatch`, method: 'post' })
}

/** 保存映射（写入映射缓存与企业行业，不触发校验入库）。 */
export function confirmMapping(
  taskId: number,
  command: MappingConfirmCommand
): Promise<ImportTaskResult> {
  return request<ImportTaskResult>({
    url: `/imports/tasks/${taskId}/mapping`,
    method: 'put',
    data: command
  })
}

/** 校验入库统计（本次导入批次口径）。 */
export interface ValidationStats {
  totalRecords: number
  validRecords: number
  duplicateRecords: number
  missingFieldRecords: number
  discardedRecords: number
}

/** 开始数据校验：显式触发校验入库（保存映射不触发）。 */
export function startValidation(taskId: number): Promise<ValidationStats> {
  return request<ValidationStats>({
    url: `/imports/tasks/${taskId}/validate`,
    method: 'post'
  })
}

/** 放弃匹配：删除待处理任务，导入终止且不产生任何入库数据。 */
export function abandonImportTask(taskId: number): Promise<null> {
  return request<null>({ url: `/imports/tasks/${taskId}`, method: 'delete' })
}

export function fetchImportSpec(): Promise<ImportSpec> {
  return request<ImportSpec>({ url: '/imports/spec', method: 'get' })
}

/** 导入任务列表项（AC-58：文件/时间/记录数/状态）。 */
export interface ImportTaskListItem {
  id: number
  taskCode: string
  fileName: string
  totalRecords: number
  status: string
  createdAt: string
}

export interface PageResult<T> {
  records: T[]
  total: number
}

export interface TaskQuery {
  keyword?: string
  status?: string
  page?: number
  pageSize?: number
}

export function fetchImportTasks(query: TaskQuery = {}): Promise<PageResult<ImportTaskListItem>> {
  return request<PageResult<ImportTaskListItem>>({ url: '/imports/tasks', method: 'get', params: query })
}

/** 打标失败重试：重新投递 ai-tagging-task。 */
export function retryTagging(taskId: number): Promise<null> {
  return request<null>({ url: `/imports/tasks/${taskId}/ai-tagging/retry`, method: 'post' })
}

/** 导入结果岗位列表项（AC-80：岗位名称/城市/月薪/原始技能标签/校验是否通过）。 */
export interface JobBrief {
  jobName: string
  city: string
  salary: string
  rawTags: string[]
  validated: boolean
}

/** 四质量指标；打标未完成时技能标签归一化完整度为字符串“标注进行中”（INV-09）。 */
export interface ImportQuality {
  requiredFieldCompleteRate: number | null
  duplicateJobCount: number
  abnormalSalaryCount: number
  tagNormalizationRate: number | string
}

export interface ImportResult {
  totalRecords: number
  validRecords: number
  duplicateRecords: number
  missingFieldRecords: number
  jobPage: PageResult<JobBrief>
  quality: ImportQuality
}

export function fetchImportResult(
  taskId: number,
  page = 1,
  pageSize = 10
): Promise<ImportResult> {
  return request<ImportResult>({
    url: `/imports/tasks/${taskId}/result`,
    method: 'get',
    params: { page, pageSize }
  })
}

/** 导入概览统计（AC-83）：无分析记录时耗时/模型版本/队列优先级为 null。 */
export interface ImportOverview {
  weekCompletedCount: number
  weekAnalyzingCount: number
  weekPendingCount: number
  todayProcessedRecords: number
  todayValidRecords: number
  analysisDurationMs: number | null
  modelVersion: string | null
  queuePriority: string | null
}

export interface HighRiskField {
  fieldName: string
  recognitionRate: number
  advice: string
}

export interface FieldRecognition {
  jobNameRecognitionRate: number
  skillExtractionRate: number
  cityStandardizationRate: number
  highRiskFields: HighRiskField[]
}

export function fetchImportOverview(): Promise<ImportOverview> {
  return request<ImportOverview>({ url: '/imports/overview', method: 'get' })
}

export function fetchFieldRecognition(): Promise<FieldRecognition> {
  return request<FieldRecognition>({ url: '/imports/field-recognition', method: 'get' })
}

/** 分析阶段（状态 DONE/RUNNING/PENDING/FAILED，由任务状态推导）。 */
export interface AnalysisStage {
  code: string
  name: string
  status: string
  detail: string
}

/** 本批次技能频次（按关联有效岗位去重计数）。 */
export interface SkillChange {
  skillName: string
  recordCount: number
}

/** 大模型产出的技能热度变化（growthPct 为相对上期增长率）。 */
export interface AiSkillHeatChange {
  skillName: string
  growthPct: number | null
}

/** 岗位命中的课程已有技能点及依据。 */
export interface AiMatchedSkillPoint {
  pointName: string
  courseName: string | null
  evidence: string | null
}

/** 外部大模型分析结果；数量类指标以库内统计为准。 */
export interface ImportAnalysisAi {
  summary: string
  newSkillCount: number
  emergingSkills: string[]
  matchedSkillPoints: AiMatchedSkillPoint[]
  confidencePct: number | null
  confidenceBenchmarkGapPp: number | null
  newJobFamilyCount: number
  skillChanges: AiSkillHeatChange[]
}

/** 导入自动分析预览（步骤4，口径=本批次有效记录）。 */
export interface ImportAnalysisPreview {
  taskCode: string
  status: string
  stages: AnalysisStage[]
  skillTagTotal: number
  jobCategoryCount: number
  dataQualityRate: number
  modelVersion: string | null
  topSkills: SkillChange[]
  aiAnalysis: ImportAnalysisAi | null
  aiStatus: string
  aiMessage: string | null
}

export function fetchImportAnalysis(taskId: number): Promise<ImportAnalysisPreview> {
  return request<ImportAnalysisPreview>({
    url: `/imports/tasks/${taskId}/analysis`,
    method: 'get'
  })
}

/** 自动触发 AI 分析：由后端基于本批次上传内容调用大模型并返回分析结果。 */
export function runImportAnalysis(taskId: number): Promise<ImportAnalysisPreview> {
  return request<ImportAnalysisPreview>({
    url: `/imports/tasks/${taskId}/analysis`,
    method: 'post',
    // 大模型分析可能超过默认 30s，单独放宽超时，避免前端误报网络异常。
    timeout: 180_000
  })
}

/** 导出异常记录（临时表废弃/异常数据 CSV）。 */
export function exportAbnormalRecords(taskId: number): Promise<Blob> {
  return download({
    url: `/imports/tasks/${taskId}/abnormal-records`,
    method: 'get',
    params: { export: true }
  })
}
