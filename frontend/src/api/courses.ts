import { download, request } from './http'

/**
 * 课程体系维护 API：体系/课程/技能点/概览/更新提示/标签候选。
 * Implements: spec.md#REQ-16~18、REQ-52~54、AC-21~23、AC-52~54；plan.md#3.2 `/course-systems/**`、`/courses/**`、`/course-updates/**`。
 */

export interface PageVO<T> {
  records: T[]
  total: number
}

export type CourseCatalog = 'CORE' | 'DIRECTION' | 'PRACTICE'

export interface CourseSystemVO {
  id: number
  majorName: string
  academicYear: string
  versionNo: string
  remark: string | null
}

export interface CourseSystemCommand {
  majorName: string
  academicYear: string
  versionNo: string
  remark?: string | null
}

export interface SyllabusUnit {
  unitName: string
  content?: string | null
  hours?: number | null
}

export interface CourseVO {
  id: number
  courseSystemId: number
  courseName: string
  courseCode: string
  catalog: CourseCatalog
  catalogLabel: string
  semester: string | null
  credits: number | null
  hours: number | null
  owner: string | null
  positioningGoal: string | null
  syllabus: SyllabusUnit[]
}

export interface CourseCommand {
  courseName: string
  courseCode: string
  catalog: CourseCatalog
  semester?: string | null
  credits?: number | null
  hours?: number | null
  owner?: string | null
  positioningGoal?: string | null
  syllabus?: SyllabusUnit[]
}

export interface SkillPointTagVO {
  id: number
  tagName: string
  tagType: string
}

export interface SkillPointVO {
  id: number
  courseId: number
  skillPointCode: string
  moduleName: string | null
  pointName: string
  abilityGoal: string | null
  bloomLevel: string | null
  bloomLabel: string | null
  tagSyncIds: number[]
  tags: SkillPointTagVO[]
}

export interface SkillPointCommand {
  skillPointCode: string
  moduleName?: string | null
  pointName: string
  abilityGoal?: string | null
  bloomLevel?: string | null
  tagSyncIds: number[]
}

export interface CatalogCountVO {
  catalog: CourseCatalog
  label: string
  count: number
}

export interface CourseOverviewVO {
  courseSystemId: number
  majorName: string
  academicYear: string
  versionNo: string
  remark: string | null
  coverageDirection: string | null
  lastUpdated: string | null
  courseTotal: number
  coursesByCatalog: CatalogCountVO[]
  skillPointTotal: number
  newSkillPointsInVersion: number | null
  pendingUpdateSkillPointCount: number
  highPriorityPendingCount: number
  knowledgeGraphCoveragePercent: number | null
  coveredIndustryTagCount: number
  industryTagTotal: number
}

export interface UpdatePromptVO {
  stdTagRef: string
  skillName: string
  growthRate: number | null
  courseCoverage: string
  suggestionText: string
  pendingUpdate: boolean
  highPriority: boolean
}

export interface TagSyncOptionVO {
  id: number
  sourceTagRef: string
  tagName: string
  tagType: string
}

export interface TagSyncResultVO {
  synced: number
  total: number
}

export interface CourseSystemQuery {
  academicYear?: string
  versionNo?: string
  page?: number
  pageSize?: number
}

export interface CourseQuery {
  catalog?: CourseCatalog | ''
  keyword?: string
  page?: number
  pageSize?: number
}

export function fetchCourseSystems(query: CourseSystemQuery = {}): Promise<PageVO<CourseSystemVO>> {
  return request<PageVO<CourseSystemVO>>({ url: '/course-systems', method: 'get', params: query })
}

export function createCourseSystem(command: CourseSystemCommand): Promise<CourseSystemVO> {
  return request<CourseSystemVO>({ url: '/course-systems', method: 'post', data: command })
}

export function updateCourseSystem(
  systemId: number,
  command: CourseSystemCommand
): Promise<CourseSystemVO> {
  return request<CourseSystemVO>({ url: `/course-systems/${systemId}`, method: 'put', data: command })
}

export function fetchCourses(
  systemId: number,
  query: CourseQuery = {}
): Promise<PageVO<CourseVO>> {
  return request<PageVO<CourseVO>>({
    url: `/course-systems/${systemId}/courses`,
    method: 'get',
    params: query
  })
}

export function createCourse(systemId: number, command: CourseCommand): Promise<CourseVO> {
  return request<CourseVO>({
    url: `/course-systems/${systemId}/courses`,
    method: 'post',
    data: command
  })
}

export function updateCourse(courseId: number, command: CourseCommand): Promise<CourseVO> {
  return request<CourseVO>({ url: `/courses/${courseId}`, method: 'put', data: command })
}

export function fetchSkillPoints(courseId: number): Promise<SkillPointVO[]> {
  return request<SkillPointVO[]>({ url: `/courses/${courseId}/skill-points`, method: 'get' })
}

export function createSkillPoint(
  courseId: number,
  command: SkillPointCommand
): Promise<SkillPointVO> {
  return request<SkillPointVO>({
    url: `/courses/${courseId}/skill-points`,
    method: 'post',
    data: command
  })
}

export function updateSkillPoint(
  skillPointId: number,
  command: SkillPointCommand
): Promise<SkillPointVO> {
  return request<SkillPointVO>({
    url: `/skill-points/${skillPointId}`,
    method: 'put',
    data: command
  })
}

export function fetchCourseOverview(systemId: number): Promise<CourseOverviewVO> {
  return request<CourseOverviewVO>({
    url: `/course-systems/${systemId}/overview`,
    method: 'get'
  })
}

export function fetchUpdatePrompts(): Promise<UpdatePromptVO[]> {
  return request<UpdatePromptVO[]>({ url: '/course-updates/prompts', method: 'get' })
}

export function fetchTagOptions(kind: 'INDUSTRY' | 'STD' = 'INDUSTRY'): Promise<TagSyncOptionVO[]> {
  return request<TagSyncOptionVO[]>({
    url: '/course-updates/tags',
    method: 'get',
    params: { kind }
  })
}

export function syncIndustryTags(): Promise<TagSyncResultVO> {
  return request<TagSyncResultVO>({ url: '/course-updates/tag-sync', method: 'post' })
}

/** 重建更新提示：同步产业标签后重新计算并持久化提示（后端既有接口）。 */
export function rebuildUpdatePrompts(): Promise<void> {
  return request<void>({ url: '/course-updates/prompts/rebuild', method: 'post' })
}

/** 建议生成结果（课程更新提示转建议）。 */
export interface SuggestionCreatedVO {
  id: number
  adjNo: string
  type: string
  priority: string
  description: string
  status: string
}

export type SyllabusExportFormat = 'PDF' | 'EXCEL'

/** 导出单课程大纲（REQ-17/AC-22）。 */
export function exportCourseSyllabus(
  courseId: number,
  format: SyllabusExportFormat
): Promise<Blob> {
  return download({
    url: `/courses/${courseId}/syllabus/export`,
    method: 'get',
    params: { format }
  })
}

/** 导出整个课程体系全部课程大纲（REQ-17/AC-22）。 */
export function exportSystemSyllabus(
  systemId: number,
  format: SyllabusExportFormat
): Promise<Blob> {
  return download({
    url: `/course-systems/${systemId}/syllabus/export`,
    method: 'get',
    params: { format }
  })
}

/** 课程更新任务（课程内容/技能点/实践项目）。 */
export interface CourseUpdateTaskVO {
  id: number
  courseId: number
  updateType: string
  dueDate: string | null
  description: string
  status: string
  createdAt: string | null
}

export interface CourseUpdateTaskCommand {
  updateType: string
  dueDate: string | null
  description: string
}

export function fetchCourseUpdateTasks(courseId: number): Promise<CourseUpdateTaskVO[]> {
  return request<CourseUpdateTaskVO[]>({
    url: `/courses/${courseId}/update-tasks`,
    method: 'get'
  })
}

export function createCourseUpdateTask(
  courseId: number,
  command: CourseUpdateTaskCommand
): Promise<CourseUpdateTaskVO> {
  return request<CourseUpdateTaskVO>({
    url: `/courses/${courseId}/update-tasks`,
    method: 'post',
    data: command
  })
}

/** 课程附件（课程大纲/教学单元文档等；项目资源下载不实现，GAP-07）。 */
export interface CourseAttachmentVO {
  id: number
  courseId: number
  originalName: string
  fileSize: number
  uploadedAt: string | null
}

export function fetchCourseAttachments(courseId: number): Promise<CourseAttachmentVO[]> {
  return request<CourseAttachmentVO[]>({
    url: `/courses/${courseId}/attachments`,
    method: 'get'
  })
}

export function uploadCourseAttachment(courseId: number, file: File): Promise<CourseAttachmentVO> {
  const data = new FormData()
  data.append('file', file)
  return request<CourseAttachmentVO>({
    url: `/courses/${courseId}/attachments`,
    method: 'post',
    data,
    headers: { 'Content-Type': 'multipart/form-data' }
  })
}

/** 下载课程附件（返回文件流，文件名取列表中的 originalName）。 */
export function downloadCourseAttachment(courseId: number, attachmentId: number): Promise<Blob> {
  return download({
    url: `/courses/${courseId}/attachments/${attachmentId}/download`,
    method: 'get'
  })
}

/** 按更新提示生成一条"课程内容"类专业调整建议（REQ-54/AC-54）。 */
export function createSuggestionFromPrompt(stdTagRef: string): Promise<SuggestionCreatedVO> {
  return request<SuggestionCreatedVO>({
    url: `/course-updates/prompts/${encodeURIComponent(stdTagRef)}/to-suggestion`,
    method: 'post'
  })
}
