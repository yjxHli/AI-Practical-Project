import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  fetchDashboardStatCards,
  fetchDataQualityCard,
  fetchEmergingWarnings,
  fetchJobDetails,
  fetchJobTrend,
  fetchLatestPeriod,
  fetchRegionComparison,
  fetchSkillRanking,
  type BottomCardsData,
  type DashboardFilter,
  type DashboardStatCards,
  type EmergingWarning,
  type JobDetail,
  type JobTrend,
  type LatestPeriod,
  type PageResult,
  type PeriodType,
  type TrendView
} from '../api/dashboard'
import { useAsyncState } from '../composables/useAsyncState'
import { useAuthStore } from './auth'

/**
 * 看板共享 Store：周期与三维筛选状态跨页共享，按指标卡/趋势/底部模块分区四态加载。
 * 不写业务规则，仅编排 API 与筛选状态；错误保留 traceId 供页面提示。
 * Implements: spec.md#REQ-12~15、REQ-29~33、REQ-35~36、AC-14、AC-18、AC-19、AC-35、AC-96、AC-97、AC-37；
 * plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

export interface DashboardFilterState extends DashboardFilter {
  region: string
  industry: string
  jobFamily: string
}

/** 当前自然季度/年份，作为首次进入看板的默认周期。 */
export function defaultPeriodValue(periodType: PeriodType, now: Date = new Date()): string {
  if (periodType === 'YEAR') {
    return String(now.getFullYear())
  }
  return `${now.getFullYear()}Q${Math.floor(now.getMonth() / 3) + 1}`
}

function defaultFilter(): DashboardFilterState {
  return {
    periodType: 'QUARTER',
    periodValue: defaultPeriodValue('QUARTER'),
    region: '',
    industry: '',
    jobFamily: ''
  }
}

/** 看板底部分页口径：与原型一致展示前 5 条并标注总数。 */
const JOB_DETAIL_PAGE_SIZE = 5

export const useDashboardStore = defineStore('dashboard', () => {
  const filter = reactive<DashboardFilterState>(defaultFilter())
  const trendView = ref<TrendView>('month')
  const latestPeriod = ref<LatestPeriod | null>(null)

  function snapshot(): DashboardFilter {
    return {
      periodType: filter.periodType,
      periodValue: filter.periodValue,
      region: filter.region,
      industry: filter.industry,
      jobFamily: filter.jobFamily
    }
  }

  const statState = useAsyncState<DashboardStatCards>(() => fetchDashboardStatCards(snapshot()))
  const trendState = useAsyncState<JobTrend>(() => fetchJobTrend(snapshot(), trendView.value))
  const emergingWarningsState = useAsyncState<EmergingWarning[]>(() => fetchEmergingWarnings(snapshot()))

  /** 岗位需求明细分页：初始页由底部聚合加载，翻页仅刷新该卡片。 */
  const jobDetailPage = ref(1)
  const jobDetailData = ref<PageResult<JobDetail> | null>(null)
  const jobDetailLoading = ref(false)
  const jobDetailError = ref<unknown>(null)
  const jobDetailPageCount = computed(() => {
    const total = jobDetailData.value?.total ?? 0
    return Math.max(1, Math.ceil(total / JOB_DETAIL_PAGE_SIZE))
  })

  const bottomState = useAsyncState<BottomCardsData>(async () => {
    const city = useAuthStore().user?.city ?? ''
    const [skillRanking, regionComparison, jobDetails, dataQuality] = await Promise.all([
      fetchSkillRanking(snapshot()),
      fetchRegionComparison(snapshot(), city || undefined),
      fetchJobDetails(snapshot(), 1, JOB_DETAIL_PAGE_SIZE),
      fetchDataQualityCard()
    ])
    jobDetailData.value = jobDetails
    jobDetailPage.value = 1
    return { skillRanking, regionComparison, jobDetails, dataQuality }
  })

  /** 切换岗位明细页：仅请求当前页，失败保留原页并显式记录错误。 */
  async function setJobDetailPage(page: number): Promise<void> {
    const target = Math.min(Math.max(page, 1), jobDetailPageCount.value)
    if (target === jobDetailPage.value && jobDetailData.value) {
      return
    }
    jobDetailLoading.value = true
    jobDetailError.value = null
    try {
      jobDetailData.value = await fetchJobDetails(snapshot(), target, JOB_DETAIL_PAGE_SIZE)
      jobDetailPage.value = target
    } catch (cause) {
      jobDetailError.value = cause
    } finally {
      jobDetailLoading.value = false
    }
  }

  function setPeriod(periodType: PeriodType, periodValue: string): void {
    filter.periodType = periodType
    filter.periodValue = periodValue
  }

  function applyFilter(next: Partial<DashboardFilterState>): void {
    Object.assign(filter, next)
  }

  function resetFilter(): void {
    const next = defaultFilter()
    if (latestPeriod.value?.periodValue) {
      next.periodType = latestPeriod.value.periodType ?? 'QUARTER'
      next.periodValue = latestPeriod.value.periodValue
    }
    Object.assign(filter, next)
  }

  /**
   * 首次进入时若仍使用自然季度/年度默认值，则回退到最近有数据的周期，
   * 避免默认 2026Q4 而数据停在 2025Q4 时整页显示 0 与“无法计算”。
   * 用户已手动切换周期时不覆盖；接口失败保留当前默认周期，不阻断页面。
   */
  async function applyLatestPeriodIfDefault(): Promise<void> {
    try {
      const latest = await fetchLatestPeriod()
      latestPeriod.value = latest
      if (!latest.periodValue) {
        return
      }
      if (filter.periodValue !== defaultPeriodValue(filter.periodType)) {
        return
      }
      filter.periodType = latest.periodType ?? 'QUARTER'
      filter.periodValue = latest.periodValue
    } catch (cause) {
      console.warn('获取最新数据周期失败，保留默认周期', cause)
    }
  }

  /** 趋势图月/年视图切换：仅刷新趋势，避免整页闪烁。 */
  async function setTrendView(view: TrendView): Promise<void> {
    if (trendView.value === view) {
      return
    }
    trendView.value = view
    await trendState.run()
  }

  async function load(): Promise<void> {
    await Promise.all([statState.run(), trendState.run(), emergingWarningsState.run(), bottomState.run()])
  }

  return {
    filter,
    trendView,
    statCards: statState.data,
    statLoading: statState.loading,
    statEmpty: statState.empty,
    statError: statState.error,
    trend: trendState.data,
    trendLoading: trendState.loading,
    trendEmpty: trendState.empty,
    trendError: trendState.error,
    emergingWarnings: emergingWarningsState.data,
    emergingWarningsLoading: emergingWarningsState.loading,
    emergingWarningsEmpty: emergingWarningsState.empty,
    emergingWarningsError: emergingWarningsState.error,
    bottomCards: bottomState.data,
    bottomLoading: bottomState.loading,
    bottomEmpty: bottomState.empty,
    bottomError: bottomState.error,
    jobDetails: jobDetailData,
    jobDetailPage,
    jobDetailPageCount,
    jobDetailLoading,
    jobDetailError,
    setJobDetailPage,
    setPeriod,
    applyFilter,
    resetFilter,
    applyLatestPeriodIfDefault,
    setTrendView,
    load
  }
})
