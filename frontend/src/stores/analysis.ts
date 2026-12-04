import { reactive, ref, shallowRef } from 'vue'
import { defineStore } from 'pinia'
import {
  convertInsightToSuggestion,
  fetchAnalysisKpi,
  fetchJobStructure,
  fetchSkillJobMatrix,
  fetchSkillTrend,
  type AnalysisFilter,
  type AnalysisKpi,
  type JobStructure,
  type JobStructureQuery,
  type SkillJobMatrix,
  type SkillTrend
} from '../api/analysis'
import type { SuggestionItem } from '../api/suggestions'
import { toAsyncError, useAsyncState, type AsyncErrorState } from '../composables/useAsyncState'
import { defaultPeriodValue } from './dashboard'
import { fetchLatestPeriod, type LatestPeriod, type PeriodType } from '../api/dashboard'

/**
 * 岗位与技能分析 Store：统一筛选（周期/城市/行业/岗位族）、4 Tab 数据按需加载、下钻与洞察转建议。
 * 缺失数据显式保留 null，不伪造；错误保留 traceId。
 * Implements: spec.md#REQ-39、REQ-41~46、AC-40~46；plan.md#3.1 Store 职责、#3.3 异常拦截。
 */

export type AnalysisTab = 'job-structure' | 'skill-trend' | 'skill-job' | 'prediction'

export interface AnalysisFilterState {
  periodType: PeriodType
  periodValue: string
  region: string
  industry: string
  jobFamily: string
}

export interface AnalysisDrillState {
  scarcityThreshold: number | null
  jobName: string
  skillTagId: number | null
}

function defaultFilter(): AnalysisFilterState {
  return {
    periodType: 'QUARTER',
    periodValue: defaultPeriodValue('QUARTER'),
    region: '',
    industry: '',
    jobFamily: ''
  }
}

export const useAnalysisStore = defineStore('analysis', () => {
  const filter = reactive<AnalysisFilterState>(defaultFilter())
  const drill = reactive<AnalysisDrillState>({ scarcityThreshold: null, jobName: '', skillTagId: null })
  const activeTab = ref<AnalysisTab>('job-structure')
  const latestPeriod = ref<LatestPeriod | null>(null)

  function snapshot(): AnalysisFilter {
    return {
      periodType: filter.periodType,
      periodValue: filter.periodValue,
      region: filter.region,
      industry: filter.industry,
      jobFamily: filter.jobFamily
    }
  }

  function jobQuery(): JobStructureQuery {
    return {
      ...snapshot(),
      scarcityThreshold: drill.scarcityThreshold,
      jobName: drill.jobName || undefined,
      skillTagId: drill.skillTagId
    }
  }

  const kpiState = useAsyncState<AnalysisKpi>(() => fetchAnalysisKpi(snapshot()))
  const jobStructureState = useAsyncState<JobStructure>(() => fetchJobStructure(jobQuery()))
  const skillTrendState = useAsyncState<SkillTrend>(() => fetchSkillTrend(snapshot()))
  const matrixState = useAsyncState<SkillJobMatrix>(() => fetchSkillJobMatrix(snapshot()))

  const insightConverting = ref(false)
  const insightError = shallowRef<AsyncErrorState | null>(null)

  /** 切换 Tab 仅加载该 Tab 数据；预测 Tab 由 PredictionPanel 自行加载（T309）。 */
  async function loadTab(tab: AnalysisTab): Promise<void> {
    activeTab.value = tab
    if (tab === 'job-structure') {
      await jobStructureState.run()
    } else if (tab === 'skill-trend') {
      await skillTrendState.run()
    } else if (tab === 'skill-job') {
      await matrixState.run()
    }
  }

  async function load(): Promise<void> {
    await kpiState.run()
    await loadTab(activeTab.value)
  }

  function setFilter(next: Partial<AnalysisFilterState>): void {
    Object.assign(filter, next)
  }

  function resetFilter(): void {
    const next = defaultFilter()
    if (latestPeriod.value?.periodValue) {
      next.periodType = latestPeriod.value.periodType ?? 'QUARTER'
      next.periodValue = latestPeriod.value.periodValue
    }
    Object.assign(filter, next)
    resetDrill()
  }

  /**
   * 首次进入且未带路由周期参数时，回退到最近有数据的周期；用户已手动选择时不覆盖。
   * 接口失败保留当前默认周期，不阻断页面加载。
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

  function setDrill(next: Partial<AnalysisDrillState>): void {
    Object.assign(drill, next)
  }

  function resetDrill(): void {
    drill.scarcityThreshold = null
    drill.jobName = ''
    drill.skillTagId = null
  }

  /** 看板下钻入口：解析路由查询参数，非法周期类型忽略。 */
  function applyRouteQuery(query: Record<string, unknown>): void {
    const read = (key: string): string => {
      const value = query[key]
      return typeof value === 'string' ? value : ''
    }
    const periodType = read('periodType').toUpperCase()
    if (periodType === 'QUARTER' || periodType === 'YEAR' || periodType === 'RECENT_4_QUARTERS') {
      filter.periodType = periodType
    }
    const periodValue = read('periodValue')
    if (periodValue) {
      filter.periodValue = periodValue
    }
    filter.region = read('region')
    filter.industry = read('industry')
    filter.jobFamily = read('jobFamily')
  }

  async function convertInsight(id: string): Promise<SuggestionItem | null> {
    insightConverting.value = true
    insightError.value = null
    try {
      return await convertInsightToSuggestion(id)
    } catch (cause) {
      insightError.value = toAsyncError(cause)
      return null
    } finally {
      insightConverting.value = false
    }
  }

  return {
    filter,
    latestPeriod,
    drill,
    activeTab,
    kpi: kpiState.data,
    kpiLoading: kpiState.loading,
    kpiError: kpiState.error,
    jobStructure: jobStructureState.data,
    jobStructureLoading: jobStructureState.loading,
    jobStructureEmpty: jobStructureState.empty,
    jobStructureError: jobStructureState.error,
    skillTrend: skillTrendState.data,
    skillTrendLoading: skillTrendState.loading,
    skillTrendError: skillTrendState.error,
    matrix: matrixState.data,
    matrixLoading: matrixState.loading,
    matrixEmpty: matrixState.empty,
    matrixError: matrixState.error,
    insightConverting,
    insightError,
    setFilter,
    resetFilter,
    applyLatestPeriodIfDefault,
    setDrill,
    resetDrill,
    applyRouteQuery,
    load,
    loadTab,
    convertInsight
  }
})
