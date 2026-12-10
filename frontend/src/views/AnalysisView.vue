<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRoute } from 'vue-router'
import {
  exportAnalysis,
  percentText,
  type AnalysisExportType
} from '../api/analysis'
import { changeRateText, fetchFilterOptions, type FilterOptions, type PeriodType } from '../api/dashboard'
import PredictionPanel from '../components/analysis/PredictionPanel.vue'
import { useAnalysisStore, type AnalysisTab } from '../stores/analysis'
import { defaultPeriodValue } from '../stores/dashboard'

/**
 * 岗位与技能分析页：4 张 KPI 卡、四个分析 Tab（岗位需求结构/技能热度趋势/技能-岗位关联/需求预测）、
 * 紧缺阈值与岗位/技能双向钻取、关联洞察转建议、导出与预测。分析结果仅供专业建设参考。
 * 视觉对齐 prototype.html `data-page="analysis"`：max-w-1560 + 12 栅格。
 * Implements: spec.md#REQ-39、REQ-41~46、REQ-72、AC-40~46；plan.md#3.1 /analysis。
 */

const route = useRoute()
const store = useAnalysisStore()
const {
  filter,
  drill,
  activeTab,
  kpi,
  kpiLoading,
  kpiError,
  jobStructure,
  jobStructureLoading,
  jobStructureError,
  skillTrend,
  skillTrendLoading,
  skillTrendError,
  matrix,
  matrixLoading,
  matrixError,
  insightConverting,
  insightError
} = storeToRefs(store)

const TABS: Array<{ code: AnalysisTab; label: string }> = [
  { code: 'job-structure', label: '岗位需求结构' },
  { code: 'skill-trend', label: '技能热度趋势' },
  { code: 'skill-job', label: '技能—岗位关联' },
  { code: 'prediction', label: '需求预测' }
]

const EXPORT_OPTIONS: Array<{ type: AnalysisExportType; label: string }> = [
  { type: 'ANALYSIS_SET', label: '导出分析集' },
  { type: 'JOB_DETAILS', label: '导出岗位明细' },
  { type: 'SKILL_LIST', label: '导出技能清单' }
]

/** 分析页筛选（spec.md#REQ-39）：城市 / 岗位族 / 周期；城市与岗位族枚举由后端字典提供。 */
const filterOptions = ref<FilterOptions>({ regions: [], industries: [], jobFamilies: [] })
const filterOptionError = ref('')
const cityOptions = computed(() => [
  { value: '', label: '长三角全域' },
  ...filterOptions.value.regions.map((region) => ({ value: region, label: region }))
])
const jobFamilyOptions = computed(() => [
  { value: '', label: '全部岗位' },
  ...filterOptions.value.jobFamilies
])
interface PeriodOption {
  value: string
  label: string
  periodType: PeriodType
  periodValue: string
}

const city = ref(filter.value.region)
const jobFamily = ref(filter.value.jobFamily)
const periodSelection = ref(periodKey(filter.value.periodType, filter.value.periodValue))
const activeSkillName = ref('')

function periodKey(periodType: PeriodType, periodValue: string): string {
  return `${periodType}:${periodValue}`
}

function quarterOf(value: string | null | undefined): { year: number; quarter: number } | null {
  if (!value) {
    return null
  }
  const matched = /^(\d{4})Q([1-4])$/.exec(value)
  return matched ? { year: Number(matched[1]), quarter: Number(matched[2]) } : null
}

function shiftQuarter(
  base: { year: number; quarter: number },
  delta: number
): { year: number; quarter: number } {
  const index = base.year * 4 + (base.quarter - 1) + delta
  return { year: Math.floor(index / 4), quarter: (index % 4) + 1 }
}

function periodLabel(periodType: PeriodType, periodValue: string): string {
  if (periodType === 'RECENT_4_QUARTERS') {
    return '近 4 个季度'
  }
  if (periodType === 'YEAR') {
    return `${periodValue} 年`
  }
  const quarter = quarterOf(periodValue)
  return quarter ? `${quarter.year} Q${quarter.quarter}` : periodValue
}

/** 周期候选：最近三个季度单季 + 近四个季度；路由带入的其他周期保留为额外选项。 */
const periodOptions = computed<PeriodOption[]>(() => {
  const base =
    quarterOf(store.latestPeriod?.periodValue) ??
    quarterOf(filter.value.periodValue) ??
    quarterOf(defaultPeriodValue('QUARTER'))!
  const options: PeriodOption[] = []
  for (let offset = 0; offset < 3; offset += 1) {
    const quarter = shiftQuarter(base, -offset)
    const periodValue = `${quarter.year}Q${quarter.quarter}`
    options.push({
      value: periodKey('QUARTER', periodValue),
      label: `${quarter.year} Q${quarter.quarter}`,
      periodType: 'QUARTER',
      periodValue
    })
  }
  const endQuarter = options[0].periodValue
  options.push({
    value: periodKey('RECENT_4_QUARTERS', endQuarter),
    label: '近 4 个季度',
    periodType: 'RECENT_4_QUARTERS',
    periodValue: endQuarter
  })
  const currentKey = periodKey(filter.value.periodType, filter.value.periodValue)
  if (!options.some((option) => option.value === currentKey)) {
    options.unshift({
      value: currentKey,
      label: periodLabel(filter.value.periodType, filter.value.periodValue),
      periodType: filter.value.periodType,
      periodValue: filter.value.periodValue
    })
  }
  return options
})

const periodLabelText = computed(
  () =>
    periodOptions.value.find((option) => option.value === periodSelection.value)?.label ??
    filter.value.periodValue
)
const familyLabel = computed(
  () => jobFamilyOptions.value.find((option) => option.value === jobFamily.value)?.label ?? '全部岗位'
)

const exportingType = ref<AnalysisExportType | null>(null)
const exportError = ref('')
const convertMessage = ref('')

function messageOf(cause: unknown): string {
  return cause instanceof Error ? cause.message : '操作失败，请稍后重试'
}

function heatText(value: number | null | undefined): string {
  return value === null || value === undefined ? '无法计算' : value.toFixed(1)
}

function salaryText(value: number | null | undefined): string {
  return value === null || value === undefined
    ? '无数据'
    : `¥${Math.round(value).toLocaleString('en-US')}`
}

/** 千分位格式（对齐原型 46,820 一类数值）。 */
function numberText(value: number): string {
  return value.toLocaleString('zh-CN')
}

function updateHintClass(hint: string | null): string {
  if (!hint) {
    return 'bg-[#f6fafc] text-[#4d7087] border-[#d3e2ed]'
  }
  if (hint.includes('优先') || hint.includes('增补')) {
    return 'bg-[#fff4f1] text-[#ab4d35] border-[#f0c8bf]'
  }
  if (hint.includes('补强') || hint.includes('建议')) {
    return 'bg-[#fff9ed] text-[#96661e] border-[#f0ddb8]'
  }
  return 'bg-[#f2fbf7] text-[#177f59] border-[#cfe3d9]'
}

function scarcityClass(status: string): string {
  if (status === '紧缺') {
    return 'bg-[#fff4f1] text-[#ab4d35] border-[#f0c8bf]'
  }
  if (status === '关注') {
    return 'bg-[#fff9ed] text-[#96661e] border-[#f0ddb8]'
  }
  return 'bg-[#f6fafc] text-[#4d7087] border-[#d3e2ed]'
}

const CHART_WIDTH = 800
const CHART_HEIGHT = 250
const CHART_PAD = { left: 60, right: 26, top: 26, bottom: 32 }
const PLOT_BOTTOM = CHART_HEIGHT - CHART_PAD.bottom
const SKILL_COLORS = ['#165d94', '#23897a', '#b58438', '#657b92', '#8e5aa8']
/** 城市条形按排名取原型 6 档蓝色。 */
const CITY_BAR_COLORS = ['#155d94', '#2b75a9', '#4689b6', '#2382bd', '#6e9ec2', '#8aafc9']

/** 图表数值缩写（对齐原型 128.6k / 19.4k）。 */
function compactNumber(value: number): string {
  if (value >= 1000) {
    const scaled = value / 1000
    return `${scaled >= 100 ? Math.round(scaled) : scaled.toFixed(1).replace(/\.0$/, '')}k`
  }
  return String(Math.round(value))
}

/** 季度轴标签：2026Q3 → 26Q3（对齐原型）。 */
function quarterAxisLabel(label: string): string {
  const matched = /^(\d{4})\s*Q([1-4])$/i.exec(label.trim())
  return matched ? `${matched[1].slice(2)}Q${matched[2]}` : label
}

/** 岗位需求结构组合图：季度需求柱 + 平均月薪折线（REQ-41）。 */
const comboQuarters = computed(() => jobStructure.value?.combo.quarters ?? [])

/** 季度列表存在但全为 0 时同样视为无数据，避免渲染空白图表。 */
const hasComboData = computed(() => comboQuarters.value.some(
  (quarter) => quarter.jobCount > 0 || quarter.avgSalary !== null && quarter.avgSalary !== undefined
))

const comboGeometry = computed(() => {
  const quarters = comboQuarters.value
  const innerWidth = CHART_WIDTH - CHART_PAD.left - CHART_PAD.right
  const innerHeight = PLOT_BOTTOM - CHART_PAD.top
  const maxJob = Math.max(...quarters.map((quarter) => quarter.jobCount), 1)
  const salaries = quarters
    .map((quarter) => quarter.avgSalary)
    .filter((value): value is number => value !== null && value !== undefined)
  const maxSalary = salaries.length > 0 ? Math.max(...salaries) : null
  const step = quarters.length > 0 ? innerWidth / quarters.length : innerWidth
  const barWidth = Math.min(48, step * 0.5)
  const bars = quarters.map((quarter, index) => {
    const height = Math.max((quarter.jobCount / maxJob) * innerHeight, quarter.jobCount > 0 ? 2 : 0)
    const center = CHART_PAD.left + step * index + step / 2
    return {
      label: quarter.label,
      center,
      x: center - barWidth / 2,
      y: PLOT_BOTTOM - height,
      width: barWidth,
      height,
      value: quarter.jobCount
    }
  })
  const salaryPoints = quarters.flatMap((quarter, index) => {
    if (quarter.avgSalary === null || quarter.avgSalary === undefined || maxSalary === null) {
      return []
    }
    return [{
      x: CHART_PAD.left + step * index + step / 2,
      y: PLOT_BOTTOM - (quarter.avgSalary / maxSalary) * innerHeight,
      value: quarter.avgSalary
    }]
  })
  const barLabels = bars
    .map((bar, index) => ({
      x: bar.center,
      y: bar.y - 4,
      text: compactNumber(bar.value),
      dark: index === bars.length - 1
    }))
    .filter((label) => label.text !== '0')
  const salaryLabels = salaryPoints.map((point) => ({
    x: point.x,
    y: point.y - 5,
    text: compactNumber(point.value)
  }))
  const leftTicks = [1, 0.75, 0.5, 0.25, 0].map((ratio, index) => ({
    y: CHART_PAD.top + (index / 4) * innerHeight,
    text: compactNumber(maxJob * ratio)
  }))
  const rightTicks = maxSalary === null
    ? []
    : [1, 0.75, 0.5, 0.25, 0.1].map((ratio, index) => ({
      y: CHART_PAD.top + (index / 4) * innerHeight,
      text: compactNumber(maxSalary * ratio)
    }))
  const xLabels = quarters.map((quarter, index) => ({
    x: CHART_PAD.left + step * index + step / 2,
    label: quarterAxisLabel(quarter.label)
  }))
  return { bars, salaryPoints, barLabels, salaryLabels, leftTicks, rightTicks, xLabels, maxJob, maxSalary }
})

const comboSalaryPolyline = computed(() =>
  comboGeometry.value.salaryPoints.map((point) => `${point.x},${point.y}`).join(' ')
)
const latestQuarter = computed(() => comboQuarters.value[comboQuarters.value.length - 1] ?? null)

/** 图表标题中的周期范围（如 2025 Q1 — 2026 Q3）。 */
const comboRange = computed(() => {
  const quarters = comboQuarters.value
  if (quarters.length === 0) {
    return ''
  }
  const format = (label: string): string => {
    const matched = /^(\d{4})\s*Q([1-4])$/i.exec(label.trim())
    return matched ? `${matched[1]} Q${matched[2]}` : label
  }
  return `${format(quarters[0].label)} — ${format(quarters[quarters.length - 1].label)}`
})

/** 城市需求分布 TOP6（REQ-41）。 */
const cityShares = computed(() => jobStructure.value?.cityDistribution.topCities ?? [])
const cityMax = computed(() => Math.max(...cityShares.value.map((item) => item.jobCount), 1))

function cityBarWidth(jobCount: number): string {
  return `${Math.max((jobCount / cityMax.value) * 100, 2)}%`
}

/** 核心技能热度折线：多技能序列，空值断线不伪造（REQ-42）。 */
const SKILL_CHART_WIDTH = 800
const SKILL_CHART_HEIGHT = 255
const SKILL_PAD = { left: 58, right: 30, top: 26, bottom: 23 }
const SKILL_PLOT_BOTTOM = SKILL_CHART_HEIGHT - SKILL_PAD.bottom
const SKILL_Y_TICKS = [100, 80, 60, 40, 20, 0].map((value, index) => ({
  value,
  y: SKILL_PAD.top + (index / 5) * (SKILL_PLOT_BOTTOM - SKILL_PAD.top)
}))

const skillChart = computed(() => {
  const series = skillTrend.value?.series ?? []
  if (series.length === 0) {
    return { series: [] as Array<{ tagName: string; color: string; segments: string[]; points: Array<{ x: number; y: number }> }>, labels: [] as Array<{ x: number; label: string }>, hasData: false }
  }
  const pointCount = Math.max(...series.map((item) => item.points.length), 1)
  const innerWidth = SKILL_CHART_WIDTH - SKILL_PAD.left - SKILL_PAD.right
  const innerHeight = SKILL_PLOT_BOTTOM - SKILL_PAD.top
  const xAt = (index: number): number =>
    SKILL_PAD.left + (pointCount === 1 ? innerWidth / 2 : (index / (pointCount - 1)) * innerWidth)
  const yAt = (heat: number): number =>
    SKILL_PAD.top + (1 - Math.max(0, Math.min(100, heat)) / 100) * innerHeight

  const plotted = series.map((item, seriesIndex) => {
    const segments: string[] = []
    const points: Array<{ x: number; y: number }> = []
    let current: string[] = []
    item.points.forEach((point, index) => {
      if (point.heatIndex === null) {
        if (current.length > 0) {
          segments.push(current.join(' '))
          current = []
        }
        return
      }
      const x = xAt(index)
      const y = yAt(point.heatIndex)
      current.push(`${x},${y}`)
      points.push({ x, y })
    })
    if (current.length > 0) {
      segments.push(current.join(' '))
    }
    return {
      tagName: item.tagName,
      color: SKILL_COLORS[seriesIndex % SKILL_COLORS.length],
      segments,
      points
    }
  })
  const labels = (series[0]?.points ?? []).map((point, index) => ({
    x: xAt(index),
    label: point.label
  }))
  return { series: plotted, labels, hasData: plotted.some((item) => item.segments.length > 0) }
})

/** 技能-岗位关联矩阵热力色阶（REQ-43，0—1）。 */
const HEAT_SCALE = ['#edf4f8', '#c4dceb', '#7fb2d1', '#2f79a7', '#0e507f']

function heatColor(value: number): string {
  const clamped = Math.max(0, Math.min(1, value))
  const index = Math.min(Math.floor(clamped * HEAT_SCALE.length), HEAT_SCALE.length - 1)
  return HEAT_SCALE[index]
}

function heatTextColor(value: number): string {
  return value >= 0.6 ? '#ffffff' : '#174663'
}

/** 将下拉选择同步回 store 筛选并刷新（REQ-39 城市/岗位族/周期）。 */
async function applyFilter(): Promise<void> {
  const option = periodOptions.value.find((item) => item.value === periodSelection.value)
  if (option) {
    store.setFilter({ periodType: option.periodType, periodValue: option.periodValue })
  }
  store.setFilter({ region: city.value, jobFamily: jobFamily.value })
  await store.load()
}

function syncSelections(): void {
  city.value = filter.value.region
  jobFamily.value = filter.value.jobFamily
  periodSelection.value = periodKey(filter.value.periodType, filter.value.periodValue)
}

async function resetFilter(): Promise<void> {
  store.resetFilter()
  activeSkillName.value = ''
  syncSelections()
  await store.load()
}

async function applyDrill(): Promise<void> {
  await store.loadTab('job-structure')
}

/** 岗位下钻：点击明细行按岗位名称重新聚合。 */
async function drillJob(jobName: string): Promise<void> {
  store.setDrill({ jobName })
  await store.loadTab('job-structure')
}

/** 技能下钻：点击核心技能标签按 skillTagId 重新聚合（spec v2.54.0）。 */
async function drillSkill(tagId: number | null, tagName: string): Promise<void> {
  if (tagId === null) {
    return
  }
  activeSkillName.value = tagName
  store.setDrill({ skillTagId: tagId })
  await store.loadTab('job-structure')
}

async function resetDrill(): Promise<void> {
  activeSkillName.value = ''
  store.resetDrill()
  await store.loadTab('job-structure')
}

async function toSuggestion(id: string): Promise<void> {
  convertMessage.value = ''
  const item = await store.convertInsight(id)
  if (item) {
    convertMessage.value = `已生成建议 ${item.adjNo}（${item.type}）`
  }
}

async function handleExport(type: AnalysisExportType): Promise<void> {
  exportingType.value = type
  exportError.value = ''
  try {
    const file = await exportAnalysis({
      type,
      periodType: filter.value.periodType,
      periodValue: filter.value.periodValue,
      region: filter.value.region,
      industry: filter.value.industry,
      jobFamily: filter.value.jobFamily
    })
    if (typeof URL.createObjectURL === 'function') {
      const url = URL.createObjectURL(file)
      const link = document.createElement('a')
      link.href = url
      link.download = `analysis-${type}.xlsx`
      link.click()
      URL.revokeObjectURL(url)
    }
  } catch (cause) {
    exportError.value = messageOf(cause)
  } finally {
    exportingType.value = null
  }
}

async function loadFilterOptions(): Promise<void> {
  filterOptionError.value = ''
  try {
    filterOptions.value = await fetchFilterOptions()
  } catch (error) {
    filterOptionError.value = error instanceof Error ? error.message : '筛选字典加载失败，请刷新后重试'
  }
}

onMounted(async () => {
  await loadFilterOptions()
  store.applyRouteQuery(route.query)
  if (!route.query.periodValue) {
    await store.applyLatestPeriodIfDefault()
  }
  syncSelections()
  await store.load()
})
</script>

<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">分析工作区</span>
          <span>产业数据 → 岗位洞察 → 专业建设依据</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">岗位需求与技能热度分析</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]" data-testid="analysis-disclaimer">
          面向软件和信息技术产业，按岗位结构、技能热度与能力关联逐层下钻，为专业方向与课程调整提供依据。分析结果仅供专业建设参考。
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <button
          v-for="option in EXPORT_OPTIONS"
          :key="option.type"
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#cfdbe8] bg-white px-3 text-[11px] font-medium text-[#34516d] hover:bg-[#f7fafc] disabled:opacity-60"
          :data-testid="`export-${option.type}`"
          :disabled="exportingType !== null"
          type="button"
          @click="handleExport(option.type)"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
          {{ option.label }}
        </button>
      </div>
    </section>
    <p v-if="exportError" class="mt-2 text-[11px] text-[#b91c1c]" data-testid="export-error">{{ exportError }}</p>

    <section
      class="mt-4 flex flex-wrap items-center gap-x-3 gap-y-2 rounded-md border border-[#dbe5ef] bg-white px-4 py-3 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
      data-testid="analysis-filters"
    >
      <div class="flex items-center gap-1.5 text-[11px] font-medium text-[#506477]">
        <svg class="ic text-[15px] text-[#1d659c]" aria-hidden="true"><use href="#i-filter-bold-duotone" /></svg>
        分析范围
      </div>
      <span class="h-4 w-px bg-[#e3eaf1]"></span>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">城市</label>
        <select
          v-model="city"
          class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
          data-testid="filter-city"
        >
          <option v-for="option in cityOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">岗位族</label>
        <select
          v-model="jobFamily"
          class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
          data-testid="filter-job-family"
        >
          <option v-for="option in jobFamilyOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </div>
      <div class="flex items-center gap-1.5">
        <label class="text-[11px] text-[#7a8a9b]">周期</label>
        <select
          v-model="periodSelection"
          class="h-7 rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[11px] text-[#2e485f] outline-none"
          data-testid="filter-period-select"
        >
          <option v-for="option in periodOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
        </select>
      </div>
      <button
        class="h-7 rounded bg-[#0f5b95] px-3 text-[11px] font-medium text-white hover:bg-[#0c4a7b]"
        type="button"
        data-testid="analysis-apply"
        @click="applyFilter"
      >
        应用
      </button>
      <button
        class="h-7 rounded border border-[#d8e2ec] bg-white px-3 text-[11px] text-[#64778a] hover:bg-[#f7fafc]"
        type="button"
        data-testid="analysis-reset"
        @click="resetFilter"
      >
        重置
      </button>
      <span class="ml-auto flex items-center gap-1.5 text-[10px] text-[#55728d]" data-testid="analysis-scope">
        <span class="h-1.5 w-1.5 rounded-full bg-[#2b7bb4]"></span>
        {{ city || '长三角全域' }} · {{ familyLabel }} · {{ periodLabelText }}
      </span>
    </section>
    <p v-if="filterOptionError" class="mt-2 text-[10px] text-[#a8382f]" data-testid="analysis-filter-options-error">{{ filterOptionError }}</p>

    <section class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-4" data-testid="analysis-kpi">
      <p v-if="kpiLoading" class="col-span-2 py-4 text-center text-[11px] text-[#7b8b9c] xl:col-span-4">加载中…</p>
      <p v-else-if="kpiError" class="col-span-2 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c] xl:col-span-4" data-testid="kpi-error">
        {{ kpiError.message }}
        <small v-if="kpiError.traceId">（traceId: {{ kpiError.traceId }}）</small>
      </p>
      <template v-else-if="kpi">
        <article class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">岗位需求总量</span>
            <svg class="ic text-[18px] text-[#2d78aa]" aria-hidden="true"><use href="#i-case-minimalistic-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
            <span data-testid="kpi-job-demand">{{ numberText(kpi.jobDemand.totalJobs) }}</span>
            <span class="ml-1 text-[10px] font-normal text-[#8191a2]">个</span>
          </div>
          <div class="mt-1 text-[10px]">
            <span class="text-[#16815b]">
              同比 <span data-testid="kpi-job-demand-yoy">{{ changeRateText(kpi.jobDemand.yoy) }}</span>
            </span>
            <span class="ml-2 text-[#8998a7]">
              较上季度 <span data-testid="kpi-job-demand-pop">{{ changeRateText(kpi.jobDemand.periodOverPeriod) }}</span>
            </span>
          </div>
          <div class="mt-1 truncate text-[9px] text-[#93a1b1]" data-testid="kpi-job-demand-scope">
            {{ kpi.jobDemand.dataScopeLabel }}
          </div>
        </article>

        <article class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">重点岗位类别</span>
            <svg class="ic text-[18px] text-[#5b6db7]" aria-hidden="true"><use href="#i-layers-minimalistic-bold-duotone" /></svg>
          </div>
          <template v-if="kpi.jobCategory.labelingInProgress">
            <div class="mt-2 text-[18px] font-semibold text-[#122d49]" data-testid="kpi-job-category">标注进行中</div>
            <div class="mt-1 text-[10px] text-[#8998a7]" data-testid="kpi-job-category-detail">
              打标完成后自动刷新岗位类别与 AI 协同岗位占比
            </div>
          </template>
          <template v-else>
            <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
              <span data-testid="kpi-job-category">{{ numberText(kpi.jobCategory.totalCategoryCount) }}</span>
              <span class="ml-1 text-[10px] font-normal text-[#8191a2]">类</span>
            </div>
            <div class="mt-1 text-[10px]" data-testid="kpi-job-category-detail">
              <span class="text-[#16815b]">新增 {{ kpi.jobCategory.newCategoryCount }} 类</span>
              <span class="ml-2 text-[#8998a7]">AI 协同岗位占比 {{ percentText(kpi.aiCollab.totalRatioPercent) }}</span>
            </div>
          </template>
        </article>

        <article class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">平均招聘周期</span>
            <svg class="ic text-[18px] text-[#b14f3f]" aria-hidden="true"><use href="#i-clock-circle-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="kpi-recruit-cycle">
            {{ kpi.recruitCycle.averageDays === null ? '无法计算' : `${kpi.recruitCycle.averageDays.toFixed(1)} 天` }}
          </div>
          <div class="mt-1 text-[10px] text-[#8998a7]" data-testid="kpi-recruit-cycle-note">
            按发布日期至导入时间近似，无可用样本时无法计算
          </div>
        </article>

        <article class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">人才供需比</span>
            <svg class="ic text-[18px] text-[#218376]" aria-hidden="true"><use href="#i-users-group-rounded-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="kpi-supply-demand">
            {{ kpi.supplyDemand.computable && kpi.supplyDemand.ratio !== null
              ? `1 : ${kpi.supplyDemand.ratio.toFixed(1)}`
              : '无法计算' }}
          </div>
          <div class="mt-1 text-[10px] text-[#8998a7]" data-testid="kpi-supply-demand-note">
            {{ kpi.supplyDemand.note ?? '缺少人才供给数据，暂无法计算' }}
          </div>
          <div class="mt-1 text-[9px] text-[#93a1b1]" data-testid="kpi-supply-demand-detail">
            需求 {{ numberText(kpi.supplyDemand.demandCount) }} · 供给 {{ numberText(kpi.supplyDemand.supplyCount) }}
          </div>
        </article>
      </template>
    </section>

    <div class="mt-4 border-b border-[#d8e2ec]">
      <div class="flex flex-wrap items-center gap-0">
        <button
          v-for="tab in TABS"
          :key="tab.code"
          class="relative h-10 border-b-2 px-4 text-[11px]"
          :class="activeTab === tab.code
            ? 'border-[#0d5b96] font-semibold text-[#0d5b96]'
            : 'border-transparent text-[#6c7d8e] hover:text-[#234f70]'"
          :data-testid="`tab-${tab.code}`"
          type="button"
          @click="store.loadTab(tab.code)"
        >
          {{ tab.label }}
        </button>
        <span class="ml-3 hidden items-center gap-1 text-[9px] text-[#99a7b5] sm:flex">
          <svg class="ic text-[12px]" aria-hidden="true"><use href="#i-refresh-line-duotone" /></svg>
          自动分析已完成
        </span>
      </div>
    </div>

    <section v-if="activeTab === 'job-structure'" class="mt-4" data-testid="job-structure-panel">
      <p v-if="jobStructureLoading" class="py-6 text-center text-[12px] text-[#7b8b9c]">加载中…</p>
      <p v-else-if="jobStructureError" class="rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="job-structure-error">
        {{ jobStructureError.message }}
      </p>
      <template v-else-if="jobStructure">
        <div class="grid grid-cols-12 gap-4">
          <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8" data-testid="job-structure-combo">
            <div class="flex flex-wrap items-center justify-between gap-3 border-b border-[#edf2f7] px-4 py-3.5">
              <div>
                <h3 class="text-[13px] font-semibold text-[#17344f]">岗位需求规模与薪酬走势</h3>
                <p class="mt-0.5 text-[10px] text-[#8b9aa9]">季度有效职位数（柱）与平均月薪（折线）{{ comboRange ? `，${comboRange}` : '' }}</p>
              </div>
              <div class="flex items-center gap-3 text-[10px] text-[#6b7e91]">
                <span class="flex items-center gap-1"><span class="h-2 w-2 rounded-sm bg-[#bdd7e9]"></span>岗位需求</span>
                <span class="flex items-center gap-1"><span class="h-0.5 w-3 bg-[#1d8574]"></span>平均月薪</span>
              </div>
            </div>
            <p v-if="!hasComboData" class="py-10 text-center text-[11px] text-[#7b8b9c]">暂无数据</p>
            <template v-else>
              <div class="px-4 pb-2 pt-3">
                <svg class="h-[250px] w-full" viewBox="0 0 800 250" role="img" aria-label="岗位需求规模与平均月薪走势">
                  <g stroke="#e8eef4">
                    <line v-for="y in [26, 74, 122, 170, 218]" :key="`grid-${y}`" x1="60" x2="774" :y1="y" :y2="y" />
                  </g>
                  <g fill="#8999a9" font-size="9" text-anchor="end">
                    <text v-for="tick in comboGeometry.leftTicks" :key="`left-${tick.y}`" x="50" :y="tick.y + 3">{{ tick.text }}</text>
                  </g>
                  <g v-if="comboGeometry.rightTicks.length" fill="#8999a9" font-size="9" text-anchor="start">
                    <text v-for="tick in comboGeometry.rightTicks" :key="`right-${tick.y}`" x="782" :y="tick.y + 3">{{ tick.text }}</text>
                  </g>
                  <g fill="#7890a5" font-size="9" text-anchor="middle">
                    <text v-for="label in comboGeometry.xLabels" :key="`x-${label.label}`" :x="label.x" y="239">{{ label.label }}</text>
                  </g>
                  <rect
                    v-for="(bar, index) in comboGeometry.bars"
                    :key="bar.label"
                    data-testid="combo-bar"
                    :x="bar.x"
                    :y="bar.y"
                    :width="bar.width"
                    :height="bar.height"
                    :fill="index === comboGeometry.bars.length - 1 ? '#2f7dab' : '#c8dce9'"
                    rx="2"
                  />
                  <g font-size="8.5" text-anchor="middle">
                    <text
                      v-for="(label, index) in comboGeometry.barLabels"
                      :key="`bar-value-${index}`"
                      :x="label.x"
                      :y="label.y"
                      :fill="label.dark ? '#1d6290' : '#58758c'"
                      :font-weight="label.dark ? 600 : 400"
                    >{{ label.text }}</text>
                  </g>
                  <polyline
                    v-if="comboGeometry.salaryPoints.length > 1"
                    data-testid="combo-salary-line"
                    :points="comboSalaryPolyline"
                    fill="none"
                    stroke="#1d8574"
                    stroke-width="2"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  />
                  <circle
                    v-for="(point, index) in comboGeometry.salaryPoints"
                    :key="`salary-${index}`"
                    data-testid="combo-salary-point"
                    :cx="point.x"
                    :cy="point.y"
                    r="3"
                    fill="#ffffff"
                    stroke="#1d8574"
                    stroke-width="1.8"
                  />
                  <g fill="#1e7d6c" font-size="8.5" text-anchor="middle">
                    <text
                      v-for="(label, index) in comboGeometry.salaryLabels"
                      :key="`salary-label-${index}`"
                      :x="label.x"
                      :y="label.y"
                    >{{ label.text }}</text>
                  </g>
                </svg>
              </div>
              <div v-if="latestQuarter" class="mx-4 mb-3 grid grid-cols-3 divide-x divide-[#e7edf4] rounded bg-[#f8fafc] py-2.5">
                <div class="px-3">
                  <div class="text-[9px] text-[#8493a3]">{{ latestQuarter.label }} 需求</div>
                  <div class="num mt-1 text-[14px] font-semibold text-[#173650]">{{ latestQuarter.jobCount }}</div>
                </div>
                <div class="px-3">
                  <div class="text-[9px] text-[#8493a3]">平均月薪</div>
                  <div class="num mt-1 text-[14px] font-semibold text-[#173650]">{{ salaryText(latestQuarter.avgSalary) }}</div>
                </div>
                <div class="px-3">
                  <div class="text-[9px] text-[#8493a3]">同比增速</div>
                  <div class="num mt-1 text-[14px] font-semibold text-[#17805b]">{{ changeRateText(kpi?.jobDemand.yoy) }}</div>
                </div>
              </div>
            </template>
          </article>

          <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-4" data-testid="city-distribution">
            <div class="flex items-center justify-between">
              <div>
                <h3 class="text-[13px] font-semibold text-[#17344f]">城市需求分布</h3>
                <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按有效职位数占比</p>
              </div>
              <span class="rounded-sm border border-[#dbe7f2] bg-[#f8fbfe] px-2 py-1 text-[9px] text-[#5f7b92]">TOP 6</span>
            </div>
            <p v-if="cityShares.length === 0" class="py-6 text-center text-[11px] text-[#7b8b9c]">暂无数据</p>
            <div v-else class="mt-4 space-y-3">
              <div v-for="(item, index) in cityShares" :key="item.city" data-testid="city-share-item">
                <div class="flex items-center justify-between text-[10px]">
                  <span class="text-[#425b71]">{{ item.city }}</span>
                  <span class="num text-[#607588]">
                    {{ numberText(item.jobCount) }} · {{ item.sharePercent === null ? '无法计算' : `${item.sharePercent.toFixed(1)}%` }}
                  </span>
                </div>
                <div class="mt-1.5 h-2 overflow-hidden rounded-sm bg-[#eef3f7]">
                  <div
                    class="h-full rounded-sm"
                    :style="{ width: cityBarWidth(item.jobCount), backgroundColor: CITY_BAR_COLORS[index % CITY_BAR_COLORS.length] }"
                  ></div>
                </div>
              </div>
            </div>
            <div class="mt-4 grid grid-cols-2 gap-2 border-t border-[#edf2f6] pt-3">
              <div>
                <div class="text-[9px] text-[#8998a7]">最高薪酬城市</div>
                <div class="mt-1 text-[11px] font-medium text-[#324d64]" data-testid="city-highest-salary">
                  {{ jobStructure.cityDistribution.highestSalaryCity ?? '无数据' }}
                  <span v-if="jobStructure.cityDistribution.highestSalary !== null && jobStructure.cityDistribution.highestSalary !== undefined" class="text-[#324d64]">
                    · {{ salaryText(jobStructure.cityDistribution.highestSalary) }}
                  </span>
                </div>
              </div>
              <div>
                <div class="text-[9px] text-[#8998a7]">最高增速城市</div>
                <div class="mt-1 text-[11px] font-medium text-[#324d64]" data-testid="city-highest-growth">
                  {{ jobStructure.cityDistribution.highestGrowthCity ?? '无数据' }}
                  <span v-if="jobStructure.cityDistribution.highestGrowthPercent !== null" class="text-[#17805b]">
                    {{ changeRateText({ computable: true, percent: jobStructure.cityDistribution.highestGrowthPercent }) }}
                  </span>
                </div>
              </div>
            </div>
          </article>
        </div>

        <article class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
          <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3.5">
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">岗位需求明细</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按需求量排序 · 支持岗位与核心技能双向下钻</p>
            </div>
            <div class="flex flex-wrap items-center gap-2">
              <span v-if="drill.jobName" class="rounded-sm border border-[#cfe1f3] bg-[#f4f9ff] px-2 py-1 text-[9px] text-[#1d67a7]">
                岗位：{{ drill.jobName }}
              </span>
              <span v-if="drill.skillTagId !== null" class="rounded-sm border border-[#cfe1f3] bg-[#f4f9ff] px-2 py-1 text-[9px] text-[#1d67a7]">
                技能：{{ activeSkillName || drill.skillTagId }}
              </span>
              <button
                v-if="drill.jobName || drill.skillTagId !== null"
                class="rounded border border-[#d6e2ec] px-2 py-1 text-[10px] text-[#315c7f] hover:bg-[#f7fafc]"
                type="button"
                data-testid="analysis-reset-drill"
                @click="resetDrill"
              >
                重置下钻
              </button>
              <label class="flex items-center gap-1 text-[10px] text-[#7d8e9e]">
                紧缺指数 ≥
                <input
                  v-model.number="drill.scarcityThreshold"
                  class="h-7 w-[64px] rounded border border-[#d8e3ed] bg-[#fbfdff] px-2 text-[10px] text-[#2e485f] outline-none"
                  type="number"
                  min="0"
                  max="100"
                  data-testid="analysis-scarcity-threshold"
                  @change="applyDrill"
                />
              </label>
              <button
                class="rounded border border-[#d6e2ec] px-2 py-1 text-[10px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-60"
                type="button"
                data-testid="export-job-details-inline"
                :disabled="exportingType !== null"
                @click="handleExport('JOB_DETAILS')"
              >
                导出明细
              </button>
            </div>
          </div>
          <div class="overflow-x-auto">
            <table class="w-full min-w-[920px] border-collapse text-left">
              <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
                <tr>
                  <th class="px-4 py-2.5 font-medium">岗位名称</th>
                  <th class="px-3 py-2.5 text-right font-medium">需求量</th>
                  <th class="px-3 py-2.5 text-right font-medium">同比</th>
                  <th class="px-3 py-2.5 text-right font-medium">平均月薪</th>
                  <th class="px-3 py-2.5 font-medium">核心技能</th>
                  <th class="px-3 py-2.5 font-medium">紧缺指数</th>
                  <th class="px-4 py-2.5 font-medium">需求判断</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-[#edf2f6] text-[10.5px] text-[#43586c]">
                <tr
                  v-for="(job, index) in jobStructure.jobs"
                  :key="job.jobName"
                  class="cursor-pointer hover:bg-[#fafcfe]"
                  :data-testid="`job-structure-row-${index}`"
                  @click="drillJob(job.jobName)"
                >
                  <td class="px-4 py-2.5 font-medium text-[#253f56]">{{ job.jobName }}</td>
                  <td class="num px-3 py-2.5 text-right font-semibold text-[#1d3b55]">{{ numberText(job.demandCount) }}</td>
                  <td class="num px-3 py-2.5 text-right" :class="job.yoy.computable ? 'text-[#16815b]' : 'text-[#8b99a8]'">
                    {{ changeRateText(job.yoy) }}
                  </td>
                  <td class="num px-3 py-2.5 text-right">{{ salaryText(job.avgSalary) }}</td>
                  <td class="px-3 py-2.5">
                    <div class="flex flex-wrap gap-1">
                      <button
                        v-for="(skill, skillIndex) in job.coreSkillTags ?? []"
                        :key="`${skill.tagName}-${skillIndex}`"
                        class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[9px] text-[#34668a] hover:bg-[#dceefa]"
                        :data-testid="`job-skill-tag-${index}-${skillIndex}`"
                        type="button"
                        @click.stop="drillSkill(skill.tagId, skill.tagName)"
                      >
                        {{ skill.tagName }}
                      </button>
                      <span v-if="(job.coreSkillTags ?? []).length === 0" class="text-[9px] text-[#93a1b1]">无数据</span>
                    </div>
                  </td>
                  <td class="px-3 py-2.5">
                    <div class="flex items-center gap-2">
                      <div class="h-1.5 w-[60px] overflow-hidden rounded-full bg-[#edf1f5]">
                        <div
                          class="h-full rounded-full"
                          :class="(job.scarcityIndex ?? 0) >= 70 ? 'bg-[#c45738]' : (job.scarcityIndex ?? 0) >= 40 ? 'bg-[#b98b48]' : 'bg-[#4c92b5]'"
                          :style="{ width: `${Math.max(job.scarcityIndex ?? 0, 2)}%` }"
                        ></div>
                      </div>
                      <span class="num text-[9px]">{{ job.scarcityIndex === null ? '无法计算' : job.scarcityIndex.toFixed(1) }}</span>
                    </div>
                  </td>
                  <td class="px-4 py-2.5">
                    <span class="rounded-sm border px-2 py-0.5 text-[9px]" :class="scarcityClass(job.scarcityStatus)">
                      {{ job.scarcityStatus }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
          <p v-if="jobStructure.jobs.length === 0" class="py-6 text-center text-[11px] text-[#7b8b9c]">暂无岗位数据</p>
        </article>
      </template>
    </section>

    <section v-else-if="activeTab === 'skill-trend'" class="mt-4" data-testid="skill-trend-panel">
      <p v-if="skillTrendLoading" class="py-6 text-center text-[12px] text-[#7b8b9c]">加载中…</p>
      <p v-else-if="skillTrendError" class="rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="skill-trend-error">
        {{ skillTrendError.message }}
      </p>
      <template v-else-if="skillTrend">
        <article class="rounded-md border border-[#dbe5ef] bg-white pb-3 shadow-[0_1px_2px_rgba(15,40,70,0.03)]" data-testid="skill-trend-chart">
          <div class="flex flex-wrap items-center justify-between gap-3 border-b border-[#edf2f7] px-4 py-3.5">
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">核心技能热度变化</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">技能热度指数 0—100，综合需求频次、薪资溢价与岗位覆盖度；空值断线不补零</p>
            </div>
            <div class="flex flex-wrap items-center gap-x-3 gap-y-1 text-[9px] text-[#6b7e91]">
              <span v-for="series in skillChart.series" :key="`legend-${series.tagName}`" class="flex items-center gap-1">
                <span class="h-1.5 w-1.5 rounded-full" :style="{ background: series.color }"></span>{{ series.tagName }}
              </span>
            </div>
          </div>
          <p v-if="!skillChart.hasData" class="py-10 text-center text-[11px] text-[#7b8b9c]">暂无热度数据</p>
          <template v-else>
            <div class="px-3 pb-2 pt-3">
              <svg class="h-[255px] w-full" viewBox="0 0 800 255" role="img" aria-label="核心技能热度变化折线图">
                <line
                  v-for="y in [26, 68, 110, 152, 194, 232]"
                  :key="`grid-${y}`"
                  x1="58"
                  x2="770"
                  :y1="y"
                  :y2="y"
                  stroke="#e8eef4"
                />
                <g fill="#8999a9" font-size="9" text-anchor="end">
                  <text v-for="tick in SKILL_Y_TICKS" :key="`skill-y-${tick.value}`" x="48" :y="tick.y + 3">{{ tick.value }}</text>
                </g>
                <g v-for="series in skillChart.series" :key="series.tagName">
                  <polyline
                    v-for="(segment, index) in series.segments"
                    :key="`${series.tagName}-${index}`"
                    data-testid="skill-trend-series"
                    :points="segment"
                    fill="none"
                    :stroke="series.color"
                    stroke-width="2.2"
                    stroke-linecap="round"
                    stroke-linejoin="round"
                  />
                  <circle
                    v-for="(point, index) in series.points"
                    :key="`${series.tagName}-point-${index}`"
                    :cx="point.x"
                    :cy="point.y"
                    r="3"
                    fill="#ffffff"
                    :stroke="series.color"
                    stroke-width="1.8"
                  />
                </g>
                <text
                  v-for="label in skillChart.labels"
                  :key="label.label"
                  :x="label.x"
                  :y="248"
                  text-anchor="middle"
                  font-size="9"
                  fill="#7890a5"
                >
                  {{ label.label }}
                </text>
              </svg>
            </div>
            <div class="mx-4 flex flex-wrap items-center gap-6 rounded bg-[#f8fafc] px-4 py-2.5 text-[9px] text-[#708297]" data-testid="skill-trend-summary">
              <span>整体热度均值 <strong class="num text-[#2b526f]">{{ heatText(skillTrend.summary.avgHeatIndex) }}</strong></span>
              <span>上升技能 <strong class="num text-[#167f5b]">{{ skillTrend.summary.risingTagCount }} 项</strong></span>
              <span>下降技能 <strong class="num text-[#a3623d]">{{ skillTrend.summary.fallingTagCount }} 项</strong></span>
              <span>去重技能 <strong class="num text-[#2b526f]">{{ skillTrend.summary.distinctTagCount }} 项</strong></span>
            </div>
          </template>
        </article>

        <article class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
          <div class="flex items-center justify-between border-b border-[#edf2f7] px-4 py-3.5">
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">技能热度明细与课程覆盖</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">热度、变化、课程覆盖三维对照，辅助识别教学供给缺口</p>
            </div>
            <button
              class="rounded border border-[#d6e2ec] px-2.5 py-1.5 text-[10px] text-[#315c7f] hover:bg-[#f7fafc] disabled:opacity-60"
              type="button"
              data-testid="export-skill-list-inline"
              :disabled="exportingType !== null"
              @click="handleExport('SKILL_LIST')"
            >
              导出技能清单
            </button>
          </div>
          <div class="overflow-x-auto">
            <table class="w-full min-w-[920px] border-collapse text-left">
              <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
                <tr>
                  <th class="px-4 py-2.5 font-medium">技能标签</th>
                  <th class="px-3 py-2.5 text-right font-medium">热度指数</th>
                  <th class="px-3 py-2.5 text-right font-medium">同比变化</th>
                  <th class="px-3 py-2.5 text-right font-medium">关联岗位</th>
                  <th class="px-3 py-2.5 font-medium">主要岗位</th>
                  <th class="px-3 py-2.5 font-medium">课程覆盖率</th>
                  <th class="px-4 py-2.5 font-medium">更新提示</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-[#edf2f6] text-[10.5px] text-[#43586c]">
                <tr v-for="(detail, index) in skillTrend.details" :key="detail.tagName" class="hover:bg-[#fafcfe]" :data-testid="`skill-trend-row-${index}`">
                  <td class="px-4 py-2.5">
                    <div class="flex items-center gap-2">
                      <span class="h-1.5 w-1.5 rounded-sm bg-[#1d659b]"></span>
                      <span class="font-medium text-[#253f56]">{{ detail.tagName }}</span>
                    </div>
                  </td>
                  <td class="num px-3 py-2.5 text-right font-semibold">{{ heatText(detail.heatIndex) }}</td>
                  <td class="num px-3 py-2.5 text-right" :class="detail.isNew ? 'text-[#ad6713]' : (detail.yoy ?? 0) >= 0 ? 'text-[#16815b]' : 'text-[#a5683f]'">
                    {{ detail.isNew ? '新晋' : percentText(detail.yoy) }}
                  </td>
                  <td class="num px-3 py-2.5 text-right">{{ detail.relatedJobCount }} 类</td>
                  <td class="px-3 py-2.5 text-[#5b7083]">{{ detail.mainJobs.join('、') || '无数据' }}</td>
                  <td class="px-3 py-2.5">{{ detail.courseCoverage ?? '无数据' }}</td>
                  <td class="px-4 py-2.5">
                    <span class="rounded-sm border px-2 py-0.5 text-[9px]" :class="updateHintClass(detail.updateHint)">
                      {{ detail.updateHint ?? '无数据' }}
                    </span>
                  </td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>
      </template>
    </section>

    <section v-else-if="activeTab === 'skill-job'" class="mt-4" data-testid="matrix-panel">
      <p v-if="matrixLoading" class="py-6 text-center text-[12px] text-[#7b8b9c]">加载中…</p>
      <p v-else-if="matrixError" class="rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="matrix-error">
        {{ matrixError.message }}
      </p>
      <template v-else-if="matrix">
        <div class="grid grid-cols-12 gap-4">
          <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8" data-testid="matrix-block">
            <div class="flex flex-wrap items-center justify-between gap-2">
              <div>
                <h3 class="text-[13px] font-semibold text-[#17344f]">技能—岗位关联矩阵</h3>
                <p class="mt-0.5 text-[10px] text-[#8b9aa9]">数值表示共现强度与岗位覆盖度综合系数，范围 0—1</p>
              </div>
              <div class="flex items-center gap-1.5 text-[9px] text-[#7f8f9f]" data-testid="matrix-heat-legend">
                <span>弱</span>
                <span v-for="color in HEAT_SCALE" :key="color" class="h-2 w-4 rounded-sm" :style="{ background: color }"></span>
                <span>强</span>
              </div>
            </div>
            <div class="mt-4 overflow-x-auto">
              <table class="w-full min-w-[680px] border-collapse text-left">
                <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
                  <tr>
                    <th class="px-3 py-2 font-medium">技能</th>
                    <th v-for="job in matrix.jobs" :key="job" class="px-3 py-2 font-medium">{{ job }}</th>
                  </tr>
                </thead>
                <tbody class="divide-y divide-[#edf2f6] text-[10px]">
                  <tr v-for="(row, index) in matrix.rows" :key="row.tagName" :data-testid="`matrix-row-${index}`">
                    <td class="px-3 py-1.5 font-medium text-[#4f677d]">{{ row.tagName }}</td>
                    <td
                      v-for="(value, valueIndex) in row.values"
                      :key="valueIndex"
                      class="px-3 py-1.5 text-center"
                      data-testid="matrix-heat-cell"
                      :style="{ background: heatColor(value), color: heatTextColor(value) }"
                    >
                      {{ value.toFixed(2) }}
                    </td>
                  </tr>
                </tbody>
              </table>
            </div>
            <div class="mt-3 border-t border-[#edf2f6] pt-2 text-[9px] text-[#93a1af]">
              系数算法：招聘文本共现频次 45% + 岗位覆盖率 35% + 技能要求权重 20%。
            </div>
          </article>

          <article class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-4" data-testid="insight-block">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">关联洞察</h3>
            </div>
            <p v-if="insightError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="insight-error">
              {{ insightError.message }}
              <small v-if="insightError.traceId">（traceId: {{ insightError.traceId }}）</small>
            </p>
            <p v-if="convertMessage" class="mt-2 text-[10px] text-[#1d4ed8]" data-testid="insight-success">{{ convertMessage }}</p>
            <div class="mt-3 space-y-2.5">
              <div
                v-for="insight in matrix.insights"
                :key="insight.id"
                class="rounded-sm border border-[#dce9f3] bg-[#f7fbfe] p-3"
                data-testid="insight-item"
              >
                <div class="flex items-center justify-between gap-2">
                  <span class="text-[10px] font-medium text-[#24516f]">{{ insight.type }}</span>
                </div>
                <div class="mt-1.5 text-[11px] font-semibold text-[#173a54]">{{ insight.title }}</div>
                <p class="mt-1 text-[9px] leading-4 text-[#718495]">{{ insight.content }}</p>
                <button
                  class="mt-2 text-[9px] text-[#236a9b] hover:underline disabled:opacity-60"
                  type="button"
                  data-testid="insight-to-suggestion"
                  :disabled="insightConverting"
                  @click="toSuggestion(insight.id)"
                >
                  将关联洞察转为课程建议
                </button>
              </div>
            </div>
          </article>
        </div>

        <article class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]">
          <div class="border-b border-[#edf2f7] px-4 py-3.5">
            <h3 class="text-[13px] font-semibold text-[#17344f]">高关联能力组合清单</h3>
            <p class="mt-0.5 text-[10px] text-[#8b9aa9]">优先用于课程模块重构与实践项目设计</p>
          </div>
          <div class="overflow-x-auto">
            <table class="w-full min-w-[820px] border-collapse text-left">
              <thead class="bg-[#f7f9fb] text-[10px] text-[#718396]">
                <tr>
                  <th class="px-4 py-2.5 font-medium">能力组合</th>
                  <th class="px-3 py-2.5 font-medium">主要岗位</th>
                  <th class="px-3 py-2.5 text-right font-medium">关联度</th>
                  <th class="px-3 py-2.5 text-right font-medium">岗位覆盖</th>
                  <th class="px-3 py-2.5 font-medium">能力层级</th>
                  <th class="px-4 py-2.5 font-medium">建设建议</th>
                </tr>
              </thead>
              <tbody class="divide-y divide-[#edf2f6] text-[10.5px] text-[#43586c]">
                <tr v-for="item in matrix.combinations" :key="item.combination" class="hover:bg-[#fafcfe]" data-testid="ability-combination">
                  <td class="px-4 py-2.5 font-medium text-[#253f56]">{{ item.combination }}</td>
                  <td class="px-3 py-2.5">{{ item.mainJobs.join('、') || '无数据' }}</td>
                  <td class="num px-3 py-2.5 text-right font-semibold text-[#1c5f90]">
                    {{ item.association === null ? '无法计算' : item.association.toFixed(2) }}
                  </td>
                  <td class="num px-3 py-2.5 text-right">{{ percentText(item.jobCoveragePercent) }}</td>
                  <td class="px-3 py-2.5">
                    <span class="rounded-sm bg-[#eef4fa] px-1.5 py-0.5 text-[9px] text-[#386b8c]">{{ item.level }}</span>
                  </td>
                  <td class="px-4 py-2.5 text-[#5d7285]">{{ item.suggestion }}</td>
                </tr>
              </tbody>
            </table>
          </div>
        </article>
      </template>
    </section>

    <section v-else-if="activeTab === 'prediction'" class="mt-4" data-testid="prediction-tab">
      <PredictionPanel
        :region="filter.region"
        :industry="filter.industry"
        :job-family="filter.jobFamily"
        :job-family-options="jobFamilyOptions"
      />
    </section>

    <footer class="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-[#dde6ef] pt-3 text-[9px] text-[#8b99a7]">
      <span>产业数据库与人才需求预测系统 · 岗位与技能分析</span>
      <span>分析结果仅供专业建设决策参考 · 数据周期 {{ filter.periodValue }}</span>
    </footer>
  </div>
</template>
