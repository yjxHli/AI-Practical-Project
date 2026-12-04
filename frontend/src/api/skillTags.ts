import { request } from './http'

/**
 * 标准技能标签体系维护 API（列表/新增/修改/合并/待处理/概览/版本记录）。
 * Implements: spec.md#REQ-07、AC-08、AC-67；plan.md#3.2 /api/v1/skill-tags。
 */

export interface PageVO<T> {
  records: T[]
  total: number
}

export interface SkillTagVO {
  id: number
  tagCode: string
  tagName: string
  tagType: string
  category: string
  relatedJobCount: number
  heatIndex: number
  yoy: number | null
  status: string
}

export interface SkillTagCommand {
  tagCode: string
  tagName: string
  tagType: string
  category: string
  status: string
}

export interface SkillTagQuery {
  keyword?: string
  category?: string
  status?: string
  tagType?: string
  page?: number
  pageSize?: number
}

export interface TagMergeCommand {
  keepTagId: number
  mergedTagIds: number[]
}

export interface MergeResultVO {
  keepTagId: number
  mergedTagIds: number[]
  affectedMappingCount: number
}

/** 待处理事项：SYNONYM_MERGE=同义词合并建议，LOW_HEAT_CLEAN=低热度清理提醒。 */
export interface PendingItemVO {
  id: number
  itemType: string
  keepTagId: number | null
  mergedTagIds: number[] | null
  lowHeatTagIds: number[] | null
  itemStatus: string
  keepTagName: string | null
  mergedTagNames: string[] | null
  lowHeatTagNames: string[] | null
}

export interface TagOverviewVO {
  totalTags: number
  categories: Array<{ category: string; tagCount: number; ratio: number }>
}

export interface TagVersionVO {
  id: number
  changeType: string
  mergedFromTagId: number | null
  mergedToTagId: number | null
  payload: unknown
  operator: string
  createdAt: string
}

export function fetchSkillTags(query: SkillTagQuery = {}): Promise<PageVO<SkillTagVO>> {
  return request<PageVO<SkillTagVO>>({ url: '/skill-tags', method: 'get', params: query })
}

export function createSkillTag(command: SkillTagCommand): Promise<SkillTagVO> {
  return request<SkillTagVO>({ url: '/skill-tags', method: 'post', data: command })
}

export function updateSkillTag(id: number, command: SkillTagCommand): Promise<SkillTagVO> {
  return request<SkillTagVO>({ url: `/skill-tags/${id}`, method: 'put', data: command })
}

export function mergeSkillTags(command: TagMergeCommand): Promise<MergeResultVO> {
  return request<MergeResultVO>({ url: '/skill-tags/merge', method: 'post', data: command })
}

export function fetchPendingItems(): Promise<PendingItemVO[]> {
  return request<PendingItemVO[]>({ url: '/skill-tags/pending-items', method: 'get' })
}

/** 采纳同义词合并建议：显式指定保留标签后进入合并流程。 */
export function acceptPendingItem(id: number, keepTagId: number): Promise<MergeResultVO> {
  return request<MergeResultVO>({
    url: `/skill-tags/pending-items/${id}/accept`,
    method: 'post',
    data: { keepTagId }
  })
}

export function fetchTagOverview(): Promise<TagOverviewVO> {
  return request<TagOverviewVO>({ url: '/skill-tags/overview', method: 'get' })
}

export function fetchTagVersions(id: number): Promise<TagVersionVO[]> {
  return request<TagVersionVO[]>({ url: `/skill-tags/${id}/versions`, method: 'get' })
}

/** 未映射标签（原始/抽取标签原文保留，映射状态显式 UNMAPPED）。 */
export interface UnmappedTagVO {
  jobTagId: number
  jobId: number
  tagName: string
  tagType: string
  tagSource: string
  mapStatus: string
}

export interface TagMappingCommand {
  tagId: number
  standardTagId: number
}

export function fetchUnmappedTags(): Promise<UnmappedTagVO[]> {
  return request<UnmappedTagVO[]>({ url: '/skill-tags/unmapped', method: 'get' })
}

/** 标签映射校正：校正结果为准并保留校正记录（AC-10）。 */
export function correctTagMapping(command: TagMappingCommand): Promise<void> {
  return request<void>({ url: '/skill-tags/mappings/correct', method: 'post', data: command })
}
