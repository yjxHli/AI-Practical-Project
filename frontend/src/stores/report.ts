import { computed, reactive, ref, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import {
  addReviewOpinion,
  createReport,
  fetchAchievements,
  fetchAnnualStats,
  fetchReportDetail,
  fetchReports,
  fetchReviewOpinions,
  fetchReviewProgress,
  fetchThreeYear,
  type AchievementItem,
  type AnnualStats,
  type ReportCommand,
  type ReportDetail,
  type ReportPage,
  type ReviewOpinion,
  type ReviewOpinionCommand,
  type ReviewProgress,
  type ThreeYearStats
} from '../api/reports'
import { toAsyncError, useAsyncState, type AsyncErrorState } from '../composables/useAsyncState'

/**
 * 报告与成果 Store：报告库筛选、在线阅读、编制、年度统计、近三年成效、评审进度与专家意见、成果台账。
 * 只做 API 编排；加载/空态/错误态统一暴露，不伪造数据。
 * Implements: spec.md#REQ-26、REQ-58~62、AC-32、AC-60~64；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */
export const useReportStore = defineStore('report', () => {
  const filter = reactive({ status: '' })

  const listState = useAsyncState<ReportPage>(() =>
    fetchReports(filter.status || undefined)
  )
  const reports = computed(() => listState.data.value?.records ?? [])

  const detail = ref<ReportDetail | null>(null)
  const detailLoading = ref(false)
  const detailError = shallowRef<AsyncErrorState | null>(null)

  const annualStats = ref<AnnualStats | null>(null)
  const annualLoading = ref(false)
  const annualError = shallowRef<AsyncErrorState | null>(null)

  const threeYear = ref<ThreeYearStats | null>(null)
  const threeYearLoading = ref(false)
  const threeYearError = shallowRef<AsyncErrorState | null>(null)

  const achievements = ref<AchievementItem[]>([])
  const achievementLoading = ref(false)
  const achievementError = shallowRef<AsyncErrorState | null>(null)

  const reviewProgress = ref<ReviewProgress | null>(null)
  const opinions = ref<ReviewOpinion[]>([])
  const reviewError = shallowRef<AsyncErrorState | null>(null)
  const opinionSaving = ref(false)
  const opinionError = shallowRef<AsyncErrorState | null>(null)

  const creating = ref(false)
  const createError = shallowRef<AsyncErrorState | null>(null)

  async function loadList(): Promise<void> {
    await listState.run()
  }

  function setStatus(status: string): void {
    filter.status = status
  }

  async function loadDetail(id: number): Promise<void> {
    detailLoading.value = true
    detailError.value = null
    reviewError.value = null
    try {
      detail.value = await fetchReportDetail(id)
      const [progress, opinionList] = await Promise.all([
        fetchReviewProgress(id),
        fetchReviewOpinions(id)
      ])
      reviewProgress.value = progress
      opinions.value = opinionList
    } catch (cause) {
      detail.value = null
      reviewProgress.value = null
      opinions.value = []
      detailError.value = toAsyncError(cause)
    } finally {
      detailLoading.value = false
    }
  }

  async function loadAnnualStats(year: number): Promise<void> {
    annualLoading.value = true
    annualError.value = null
    try {
      annualStats.value = await fetchAnnualStats(year)
    } catch (cause) {
      annualStats.value = null
      annualError.value = toAsyncError(cause)
    } finally {
      annualLoading.value = false
    }
  }

  async function loadThreeYear(): Promise<void> {
    threeYearLoading.value = true
    threeYearError.value = null
    try {
      threeYear.value = await fetchThreeYear()
    } catch (cause) {
      threeYear.value = null
      threeYearError.value = toAsyncError(cause)
    } finally {
      threeYearLoading.value = false
    }
  }

  async function loadAchievements(year: number): Promise<void> {
    achievementLoading.value = true
    achievementError.value = null
    try {
      achievements.value = await fetchAchievements(year)
    } catch (cause) {
      achievements.value = []
      achievementError.value = toAsyncError(cause)
    } finally {
      achievementLoading.value = false
    }
  }

  async function create(command: ReportCommand): Promise<boolean> {
    creating.value = true
    createError.value = null
    try {
      const created = await createReport(command)
      await loadList()
      await loadDetail(created.id)
      return true
    } catch (cause) {
      createError.value = toAsyncError(cause)
      return false
    } finally {
      creating.value = false
    }
  }

  /** 外部专家录入评审意见：成功后追加到列表（只读流程，无状态修改入口）。 */
  async function addOpinion(id: number, command: ReviewOpinionCommand): Promise<boolean> {
    opinionSaving.value = true
    opinionError.value = null
    try {
      const created = await addReviewOpinion(id, command)
      opinions.value = [...opinions.value, created]
      if (detail.value) {
        detail.value = await fetchReportDetail(id)
      }
      return true
    } catch (cause) {
      opinionError.value = toAsyncError(cause)
      return false
    } finally {
      opinionSaving.value = false
    }
  }

  return {
    filter,
    reports,
    listLoading: listState.loading,
    listError: listState.error,
    detail,
    detailLoading,
    detailError,
    annualStats,
    annualLoading,
    annualError,
    threeYear,
    threeYearLoading,
    threeYearError,
    achievements,
    achievementLoading,
    achievementError,
    reviewProgress,
    opinions,
    reviewError,
    opinionSaving,
    opinionError,
    creating,
    createError,
    loadList,
    setStatus,
    loadDetail,
    loadAnnualStats,
    loadThreeYear,
    loadAchievements,
    create,
    addOpinion
  }
})
