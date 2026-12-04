import { ref } from 'vue'
import { defineStore } from 'pinia'
import {
  acceptPendingItem,
  createSkillTag,
  fetchPendingItems,
  fetchSkillTags,
  fetchTagOverview,
  fetchTagVersions,
  mergeSkillTags,
  updateSkillTag,
  type MergeResultVO,
  type PendingItemVO,
  type SkillTagCommand,
  type SkillTagQuery,
  type SkillTagVO,
  type TagOverviewVO,
  type TagVersionVO
} from '../api/skillTags'
import { toAsyncError, type AsyncErrorState } from '../composables/useAsyncState'

/**
 * 标签体系维护 Store：列表/待处理/概览/版本状态协调（不写业务规则）。
 * Implements: plan.md#3.1 Store 职责、#3.2 /api/v1/skill-tags；spec.md#REQ-07、AC-08、AC-67。
 */

export const useLabelStore = defineStore('label', () => {
  const tags = ref<SkillTagVO[]>([])
  const total = ref(0)
  const page = ref(1)
  const size = ref(10)
  const lastQuery = ref<SkillTagQuery>({})
  const pendingItems = ref<PendingItemVO[]>([])
  const overview = ref<TagOverviewVO | null>(null)
  const versions = ref<TagVersionVO[]>([])
  const loading = ref(false)
  const error = ref<AsyncErrorState | null>(null)

  async function loadTags(query: SkillTagQuery = lastQuery.value): Promise<void> {
    lastQuery.value = query
    loading.value = true
    error.value = null
    try {
      const result = await fetchSkillTags({ page: page.value, pageSize: size.value, ...query })
      tags.value = result.records
      total.value = result.total
    } catch (cause) {
      error.value = toAsyncError(cause)
    } finally {
      loading.value = false
    }
  }

  /** 条件查询：重置到第一页。 */
  async function searchTags(query: SkillTagQuery): Promise<void> {
    page.value = 1
    await loadTags(query)
  }

  /** 分页翻页：沿用上一次查询条件。 */
  async function goToPage(target: number): Promise<void> {
    if (target < 1) {
      return
    }
    page.value = target
    await loadTags()
  }

  /** 新增即生效（无审核）：保存后刷新列表与概览。 */
  async function createTag(command: SkillTagCommand): Promise<SkillTagVO> {
    const created = await createSkillTag(command)
    await loadTags()
    await loadOverview()
    return created
  }

  async function updateTag(id: number, command: SkillTagCommand): Promise<SkillTagVO> {
    const updated = await updateSkillTag(id, command)
    await loadTags()
    await loadOverview()
    return updated
  }

  /** 合并后刷新列表、待处理事项与概览（统计口径随之反映，AC-67）。 */
  async function merge(
    keepTagId: number,
    mergedTagIds: number[]
  ): Promise<MergeResultVO> {
    const result = await mergeSkillTags({ keepTagId, mergedTagIds })
    await loadTags()
    await loadPending()
    await loadOverview()
    return result
  }

  async function loadPending(): Promise<void> {
    try {
      pendingItems.value = await fetchPendingItems()
    } catch (cause) {
      error.value = toAsyncError(cause)
    }
  }

  /** 采纳同义词合并建议：合并后刷新待处理与列表。 */
  async function acceptPending(id: number, keepTagId: number): Promise<MergeResultVO> {
    const result = await acceptPendingItem(id, keepTagId)
    await loadPending()
    await loadTags()
    await loadOverview()
    return result
  }

  async function loadOverview(): Promise<void> {
    try {
      overview.value = await fetchTagOverview()
    } catch (cause) {
      error.value = toAsyncError(cause)
    }
  }

  async function loadVersions(id: number): Promise<void> {
    try {
      versions.value = await fetchTagVersions(id)
    } catch (cause) {
      error.value = toAsyncError(cause)
    }
  }

  return {
    tags,
    total,
    page,
    size,
    pendingItems,
    overview,
    versions,
    loading,
    error,
    loadTags,
    searchTags,
    goToPage,
    createTag,
    updateTag,
    merge,
    loadPending,
    acceptPending,
    loadOverview,
    loadVersions
  }
})
