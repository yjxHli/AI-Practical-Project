<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import { fetchLatestPeriod } from '../api/dashboard'
import { fetchCourseSystems, type CourseSystemVO } from '../api/courses'
import { fetchReports, type ReportItem } from '../api/reports'
import ExportActions from '../components/ExportActions.vue'
import { exportSuggestions, type ExportFormat } from '../api/exports'
import {
  fetchAdjustmentImpact,
  fetchAdjustmentWindow,
  fetchSuggestionEvidence,
  restartAdjustmentWindow,
  startAdjustmentWindow,
  submitWindowReview,
  type AdjustmentImpact,
  type AdjustmentWindow,
  type AdjustmentWindowStartCommand,
  type ReviewAction,
  type ReviewStage,
  type SuggestionEvidence,
  type SuggestionGenCommand,
  type SuggestionPeriodType,
  type SuggestionScope
} from '../api/suggestions'
import { hasPermission, usePermission } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import { defaultPeriodValue } from '../stores/dashboard'
import { useSuggestionStore } from '../stores/suggestion'

/**
 * 专业调整建议页：生成向导（预估/异步进度）、清单统计与类型/状态筛选、卡片内依据展开、
 * 逐条采纳、调整窗口与评审进度、调整影响评估。采纳仅改建议状态（INV-05）。
 * 视觉对齐 prototype.html `data-page="adjustments"`：max-w-1560 + 12 栅格。
 * Implements: spec.md#REQ-19、REQ-21、REQ-47~50、AC-24、AC-26、AC-47~50；plan.md#3.1 /suggestions。
 */

const router = useRouter()
const store = useSuggestionStore()
const auth = useAuthStore()
const { role } = usePermission()

const {
  filter,
  stats,
  items,
  loading,
  error,
  estimate,
  estimating,
  estimateError,
  task,
  generating,
  taskError,
  adoptingId,
  adoptError
} = storeToRefs(store)

const SCOPES: Array<{ code: SuggestionScope; label: string }> = [
  { code: 'DIRECTION', label: '专业方向' },
  { code: 'COURSE_CONTENT', label: '课程内容' },
  { code: 'SKILL_POINT', label: '知识技能点' }
]

const TABS: Array<{ code: string; label: string }> = [
  { code: '', label: '全部' },
  ...SCOPES
]

const STATUS_OPTIONS = [
  { code: '', label: '全部状态' },
  { code: 'PENDING', label: '待确认' },
  { code: 'CONFIRMED', label: '已确认' },
  { code: 'ARCHIVED', label: '归档参考' }
]

const systems = ref<CourseSystemVO[]>([])
const systemError = ref('')
const reportOptions = ref<ReportItem[]>([])
const reportFilterError = ref('')
const selectedYear = ref('')
const selectedVersion = ref('')

const wizard = reactive({
  scopes: ['DIRECTION', 'COURSE_CONTENT', 'SKILL_POINT'] as SuggestionScope[],
  remark: ''
})
const wizardError = ref('')
const showWizard = ref(false)

/** 分析依据周期候选：最近季度（最新）/ 上一季度 / 近四个季度合并（spec.md#REQ-19）。 */
const latestQuarter = ref(defaultPeriodValue('QUARTER'))
const periodSelection = ref('')

interface PeriodOption {
  value: string
  label: string
  periodType: SuggestionPeriodType
  periodValue: string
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

const academicYears = computed(() =>
  Array.from(new Set(systems.value.map((system) => system.academicYear))).sort((a, b) =>
    b.localeCompare(a)
  )
)
const versions = computed(() =>
  systems.value
    .filter((system) => system.academicYear === selectedYear.value)
    .map((system) => system.versionNo)
)
const selectedSystem = computed(() =>
  systems.value.find(
    (system) =>
      system.academicYear === selectedYear.value && system.versionNo === selectedVersion.value
  )
)
const periodOptions = computed<PeriodOption[]>(() => {
  const base = quarterOf(latestQuarter.value) ?? quarterOf(defaultPeriodValue('QUARTER'))!
  const latest = `${base.year}Q${base.quarter}`
  const previous = shiftQuarter(base, -1)
  const previousValue = `${previous.year}Q${previous.quarter}`
  return [
    {
      value: `QUARTER:${latest}`,
      label: `${base.year} Q${base.quarter}（最新）`,
      periodType: 'QUARTER',
      periodValue: latest
    },
    {
      value: `QUARTER:${previousValue}`,
      label: `${previous.year} Q${previous.quarter}`,
      periodType: 'QUARTER',
      periodValue: previousValue
    },
    {
      value: `RECENT_4_QUARTERS:${latest}`,
      label: '近四个季度合并',
      periodType: 'RECENT_4_QUARTERS',
      periodValue: latest
    }
  ]
})
const wizardSubtitle = computed(() => {
  const matched = /^(\d{4})-(\d{4})$/.exec(selectedYear.value)
  return matched
    ? `基于最新产业分析结果生成 ${matched[2]} 级调整建议`
    : '基于最新产业分析结果生成专业调整建议'
})

const evidence = ref<SuggestionEvidence | null>(null)
const evidenceError = ref('')
const evidenceCache = reactive<Record<number, SuggestionEvidence>>({})
const evidenceLoadingId = ref<number | null>(null)
const expandedId = ref<number | null>(null)
/** 建议清单分页：每页 5 条（2026-12-08 用户裁决）。 */
const PAGE_SIZE = 5
const page = ref(1)

const windowInfo = ref<AdjustmentWindow | null>(null)
const windowError = ref('')

const reviewTarget = ref<{ stageOrder: number; stageName: string; action: ReviewAction } | null>(null)
const reviewOpinion = ref('')
const reviewError = ref('')
const reviewing = ref(false)
const showRestartConfirm = ref(false)
const restarting = ref(false)
const restartError = ref('')
const showStartReview = ref(false)
const starting = ref(false)
const startError = ref('')
const startForm = reactive({ windowName: '', startDate: '', endDate: '' })

const impact = ref<AdjustmentImpact | null>(null)
const impactError = ref('')

/** 采纳入口仅对“建议审阅确认”权限点开放，其余角色只读。 */
const canApprove = computed(() =>
  hasPermission({ role: role.value, permissions: auth.permissions }, '建议审阅确认')
)

const pageCount = computed(() => Math.max(1, Math.ceil(items.value.length / PAGE_SIZE)))
const visibleItems = computed(() =>
  items.value.slice((page.value - 1) * PAGE_SIZE, page.value * PAGE_SIZE)
)
watch(pageCount, (count) => {
  if (page.value > count) {
    page.value = count
  }
})
const targetGradeLabel = computed(() => {
  const year = impact.value?.academicYear || selectedYear.value
  const matched = /^(\d{4})-(\d{4})$/.exec(year)
  return matched ? `${matched[2]} 级` : '专业'
})

function isStageDone(status: string): boolean {
  return status.includes('完成') || status.includes('通过')
}

function isStageActive(status: string): boolean {
  return status.includes('进行') || status.includes('评审中')
}

const reviewProgress = computed(() => {
  const stages = windowInfo.value?.stages ?? []
  if (stages.length === 0) {
    return 0
  }
  const done = stages.filter((stage) => isStageDone(stage.reviewStatus)).length
  return Math.round((done / stages.length) * 100)
})

/** 当前可操作阶段：首个未通过阶段（-1 表示评审已完成）。 */
const currentStageIndex = computed(() => {
  const stages = windowInfo.value?.stages ?? []
  return stages.findIndex((stage) => !isStageDone(stage.reviewStatus))
})

function messageOf(cause: unknown): string {
  return cause instanceof Error ? cause.message : '加载失败，请稍后重试'
}

function percentText(value: number | null): string {
  return value === null || value === undefined ? '无法计算' : `${value.toFixed(1)}%`
}

function countText(value: number | null): string {
  return value === null || value === undefined ? '无数据' : String(value)
}

function typeClass(type: string): string {
  if (type === '专业方向') {
    return 'border-[#c8dff0] bg-[#f2f8fe] text-[#1b6395]'
  }
  if (type === '课程内容') {
    return 'border-[#d9d8ef] bg-[#f7f6fe] text-[#5a5ca5]'
  }
  return 'border-[#d4e7dd] bg-[#f4fbf7] text-[#28755b]'
}

function priorityClass(priority: string): string {
  if (priority === '高') {
    return 'bg-[#fff1ed] text-[#ad5138]'
  }
  if (priority === '中') {
    return 'bg-[#fff7e8] text-[#9b6921]'
  }
  return 'bg-[#eef9f3] text-[#197d5b]'
}

function statusClass(status: string): string {
  if (status === '已确认') {
    return 'border-[#bfe3d4] bg-[#f2fbf7] text-[#177f59]'
  }
  if (status === '归档参考') {
    return 'border-[#d3e2ed] bg-[#f6fafc] text-[#4d7087]'
  }
  return 'border-[#f0dcb8] bg-[#fffaf1] text-[#9c6a22]'
}

function stageClass(status: string): string {
  if (isStageDone(status)) {
    return 'bg-[#e5f6ef] text-[#1b8060]'
  }
  if (status.includes('驳回')) {
    return 'bg-[#fdecec] text-[#b33a3a]'
  }
  if (isStageActive(status)) {
    return 'border-2 border-[#d6a34d] bg-[#fffaf1] text-[#9b6921]'
  }
  return 'border border-[#d2dee8] bg-[#f8fafb] text-[#8a99a7]'
}

/** 打开评审操作弹窗：通过可选意见，驳回必填意见。 */
function openReview(stage: ReviewStage, action: ReviewAction): void {
  reviewTarget.value = { stageOrder: stage.stageOrder, stageName: stage.reviewLevel, action }
  reviewOpinion.value = ''
  reviewError.value = ''
}

function closeReview(): void {
  if (reviewing.value) {
    return
  }
  reviewTarget.value = null
  reviewOpinion.value = ''
  reviewError.value = ''
}

/** 打开发起新评审弹窗：默认继承当前窗口起止日期。 */
function openStartReview(): void {
  startForm.windowName = ''
  startForm.startDate = windowInfo.value?.startDate ?? ''
  startForm.endDate = windowInfo.value?.endDate ?? ''
  startError.value = ''
  showStartReview.value = true
}

/** 发起新的评审主题：新建窗口并从首阶段开始，历史评审保留。 */
async function submitStartReview(): Promise<void> {
  const windowName = startForm.windowName.trim()
  if (!windowName) {
    startError.value = '请填写评审主题'
    return
  }
  starting.value = true
  startError.value = ''
  try {
    const command: AdjustmentWindowStartCommand = {
      windowName,
      startDate: startForm.startDate || undefined,
      endDate: startForm.endDate || undefined
    }
    windowInfo.value = await startAdjustmentWindow(command)
    windowError.value = ''
    showStartReview.value = false
  } catch (cause) {
    startError.value = messageOf(cause)
  } finally {
    starting.value = false
  }
}

/** 重新发起调整建议评审：清空审批记录并从首阶段开始。 */
async function restartReview(): Promise<void> {
  restarting.value = true
  restartError.value = ''
  try {
    windowInfo.value = await restartAdjustmentWindow()
    windowError.value = ''
    showRestartConfirm.value = false
  } catch (cause) {
    restartError.value = messageOf(cause)
  } finally {
    restarting.value = false
  }
}

/** 提交当前阶段评审：成功后原地刷新阶段状态、进度与待确认数。 */
async function submitReview(): Promise<void> {
  if (!reviewTarget.value) {
    return
  }
  const opinion = reviewOpinion.value.trim()
  if (reviewTarget.value.action === 'REJECT' && !opinion) {
    reviewError.value = '驳回须填写评审意见'
    return
  }
  reviewing.value = true
  reviewError.value = ''
  try {
    windowInfo.value = await submitWindowReview({
      stageOrder: reviewTarget.value.stageOrder,
      action: reviewTarget.value.action,
      opinion
    })
    windowError.value = ''
    reviewTarget.value = null
    reviewOpinion.value = ''
  } catch (cause) {
    reviewError.value = messageOf(cause)
  } finally {
    reviewing.value = false
  }
}

/** 向导校验：目标体系/周期/范围缺一不可；silent 用于自动预估时不打扰用户。 */
function buildCommand(silent = false): SuggestionGenCommand | null {
  if (!silent) {
    wizardError.value = ''
  }
  const system = selectedSystem.value
  if (!system) {
    if (!silent) {
      wizardError.value = '请选择目标课程体系'
    }
    return null
  }
  const period = periodOptions.value.find((option) => option.value === periodSelection.value)
  if (!period) {
    if (!silent) {
      wizardError.value = '请选择分析依据周期'
    }
    return null
  }
  if (wizard.scopes.length === 0) {
    if (!silent) {
      wizardError.value = '请至少选择一个建议范围'
    }
    return null
  }
  return {
    academicYear: system.academicYear,
    versionNo: system.versionNo,
    periodType: period.periodType,
    periodValue: period.periodValue,
    scopes: [...wizard.scopes],
    remark: wizard.remark.trim()
  }
}

async function submitPreCheck(): Promise<void> {
  const command = buildCommand(true)
  if (command) {
    await store.preCheck(command)
  }
}

/** 弹窗打开后条件变化自动刷新预估（预计条数/耗时/样本量）。 */
watch([selectedYear, selectedVersion, periodSelection], () => {
  if (showWizard.value) {
    void submitPreCheck()
  }
})
watch(
  () => wizard.scopes.join(','),
  () => {
    if (showWizard.value) {
      void submitPreCheck()
    }
  }
)

async function openWizard(): Promise<void> {
  showWizard.value = true
  if (!periodSelection.value) {
    periodSelection.value = periodOptions.value[0].value
  }
  await submitPreCheck()
}

async function submitGenerate(): Promise<void> {
  const command = buildCommand()
  if (!command) {
    return
  }
  const progress = await store.generate(command)
  if (progress?.status === 'COMPLETED') {
    page.value = 1
    await store.loadList()
  }
}

async function selectTab(code: string): Promise<void> {
  page.value = 1
  store.setFilter({ type: code })
  await store.loadList()
}

async function changeStatus(): Promise<void> {
  page.value = 1
  await store.loadList()
}

/** 关联报告筛选：仅展示报告编制时手动多选关联的建议。 */
async function changeReport(): Promise<void> {
  page.value = 1
  await store.loadList()
}

function changePage(delta: number): void {
  page.value = Math.min(Math.max(page.value + delta, 1), pageCount.value)
}

async function loadReports(): Promise<void> {
  try {
    reportOptions.value = (await fetchReports()).records
  } catch (cause) {
    reportFilterError.value = messageOf(cause)
  }
}

/** 读取依据：expand=true 时同时展开卡片；右栏始终同步当前选中建议依据。 */
async function loadEvidence(id: number, expand: boolean): Promise<void> {
  evidenceError.value = ''
  if (expand) {
    expandedId.value = expandedId.value === id ? null : id
  }
  if (evidenceCache[id]) {
    evidence.value = evidenceCache[id]
    return
  }
  evidenceLoadingId.value = id
  try {
    const data = await fetchSuggestionEvidence(id)
    evidenceCache[id] = data
    evidence.value = data
  } catch (cause) {
    evidenceError.value = messageOf(cause)
  } finally {
    evidenceLoadingId.value = null
  }
}

function openEvidence(id: number): Promise<void> {
  return loadEvidence(id, true)
}

async function loadSystems(): Promise<void> {
  try {
    const page = await fetchCourseSystems({})
    systems.value = page.records
    if (!selectedYear.value && academicYears.value.length > 0) {
      selectedYear.value = academicYears.value[0]
    }
    if (!selectedVersion.value && versions.value.length > 0) {
      selectedVersion.value = versions.value[0]
    }
  } catch (cause) {
    systemError.value = messageOf(cause)
  }
}

/** 读取最近有数据季度，作为「（最新）」周期选项的基准。 */
async function loadLatestPeriod(): Promise<void> {
  try {
    const latest = await fetchLatestPeriod()
    if (latest?.periodValue) {
      latestQuarter.value = latest.periodValue
    }
  } catch (cause) {
    console.warn('获取最新分析周期失败，使用当前季度', cause)
  }
  if (!periodSelection.value) {
    periodSelection.value = periodOptions.value[0].value
  }
}

async function loadWindow(): Promise<void> {
  windowError.value = ''
  try {
    windowInfo.value = await fetchAdjustmentWindow()
  } catch (cause) {
    windowInfo.value = null
    windowError.value = messageOf(cause)
  }
}

async function loadImpact(): Promise<void> {
  impactError.value = ''
  try {
    impact.value = await fetchAdjustmentImpact()
  } catch (cause) {
    impact.value = null
    impactError.value = messageOf(cause)
  }
}

function goAnalysis(): void {
  void router.push('/analysis')
}

function goReports(): void {
  void router.push('/reports')
}

/** 建议报告导出：按当前类型/状态筛选导出 PDF/Excel，与清单同口径（REQ-73）。 */
function exportSuggestionReport(format: ExportFormat): Promise<Blob> {
  return exportSuggestions({
    type: store.filter.type || undefined,
    status: store.filter.status || undefined,
    format
  })
}

async function loadInitialList(): Promise<void> {
  await store.loadList()
  if (items.value.length > 0) {
    await loadEvidence(items.value[0].id, false)
  }
}

function tabCount(code: string): number {
  if (!stats.value) {
    return 0
  }
  if (code === 'DIRECTION') {
    return stats.value.directionCount
  }
  if (code === 'COURSE_CONTENT') {
    return stats.value.courseContentCount
  }
  if (code === 'SKILL_POINT') {
    return stats.value.skillPointCount
  }
  return stats.value.total
}

onMounted(() => {
  void loadSystems()
  void loadLatestPeriod()
  void loadReports()
  void loadInitialList()
  void loadWindow()
  void loadImpact()
})
</script>

<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8">
    <section class="flex flex-wrap items-start justify-between gap-4" data-testid="suggestion-page-header">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">培养方案决策</span>
          <span>产业分析结果 → 专业、课程、技能点</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">{{ targetGradeLabel }}专业动态调整建议</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          依据最新产业分析结果生成，经院内评审、校级审定后进入培养方案修订。
        </p>
      </div>
      <div class="flex flex-wrap items-center gap-2">
        <ExportActions :handler="exportSuggestionReport" filename-base="suggestions" />
        <button
          v-if="canApprove"
          class="flex h-8 items-center gap-1.5 rounded-md border border-[#c7d9e8] bg-white px-3 text-[11px] font-medium text-[#236a9b] hover:bg-[#f6fafc]"
          type="button"
          data-testid="window-start"
          @click="openStartReview"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-add-circle-linear" /></svg>
          发起新评审
        </button>
        <button
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d]"
          type="button"
          data-testid="wizard-open"
          @click="openWizard"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-magic-stick-3-linear" /></svg>
          生成新建议
        </button>
      </div>
    </section>

    <section class="mt-4 flex flex-wrap items-center justify-between gap-3 rounded-md border border-[#cfe0ef] bg-[#f6fafe] px-4 py-3" data-testid="adjustment-window-banner">
      <div class="flex items-center gap-3">
        <div class="grid h-9 w-9 place-items-center rounded bg-[#e4f1fc]">
          <svg class="ic text-[20px] text-[#1b6498]" aria-hidden="true"><use href="#i-calendar-mark-bold-duotone" /></svg>
        </div>
        <div>
          <div class="text-[11px] font-semibold text-[#234762]">{{ windowInfo?.windowName ?? '培养方案调整周期' }}</div>
          <div class="mt-0.5 text-[10px] text-[#6f8496]">
            <template v-if="windowInfo">{{ windowInfo.startDate }} 至 {{ windowInfo.endDate }} · 当前处于「{{ windowInfo.currentStage }}」阶段</template>
            <template v-else>调整窗口加载中…</template>
          </div>
        </div>
      </div>
      <div class="flex flex-wrap items-center gap-4 text-[10px] text-[#5c758a]">
        <span class="flex items-center gap-1.5">
          <svg class="ic text-[13px] text-[#4b84aa]" aria-hidden="true"><use href="#i-database-bold-duotone" /></svg>
          目标体系：{{ impact ? `${impact.academicYear} ${impact.versionNo}` : '课程体系' }}
        </span>
        <span class="flex items-center gap-1.5">
          <svg class="ic text-[13px] text-[#4b84aa]" aria-hidden="true"><use href="#i-shield-check-bold-duotone" /></svg>
          评审阶段：{{ windowInfo?.currentStage ?? '—' }}
        </span>
      </div>
    </section>
    <p v-if="windowError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="window-error">{{ windowError }}</p>

    <section class="mt-4 grid grid-cols-2 gap-3.5 xl:grid-cols-4" data-testid="suggestion-kpi">
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">建议总数</span>
          <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#3e6c8c]">{{ stats?.total ?? 0 }}</span>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="stats-total">{{ stats?.total ?? '—' }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">条</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">高优先级 {{ stats?.highPriorityCount ?? 0 }} 条</div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">专业方向</span>
          <svg class="ic text-[16px] text-[#2e76a7]" aria-hidden="true"><use href="#i-route-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="stats-direction">{{ stats?.directionCount ?? '—' }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">项</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">
          新增 {{ stats?.directionNewCount ?? 0 }} · 优化 {{ stats?.directionOptimizeCount ?? 0 }}
        </div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">课程调整</span>
          <svg class="ic text-[16px] text-[#5f6fb5]" aria-hidden="true"><use href="#i-book-2-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="stats-course-content">{{ stats?.courseContentCount ?? '—' }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">门</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">
          新增 {{ stats?.courseNewCount ?? 0 }} · 重构 {{ stats?.courseRefactorCount ?? 0 }}
        </div>
      </article>
      <article class="rounded-md border border-[#dce5ef] bg-white p-3.5">
        <div class="flex items-center justify-between">
          <span class="text-[10px] text-[#687e92]">知识技能点</span>
          <svg class="ic text-[16px] text-[#278276]" aria-hidden="true"><use href="#i-checklist-minimalistic-bold-duotone" /></svg>
        </div>
        <div class="num mt-2 text-[23px] font-semibold text-[#122d49]">
          <span data-testid="stats-skill-point">{{ stats?.skillPointCount ?? '—' }}</span>
          <span class="ml-1 text-[9px] font-normal text-[#8494a4]">组</span>
        </div>
        <div class="mt-1 text-[9px] text-[#8d9ba9]">共 {{ stats?.skillPointCount ?? 0 }} 组建议</div>
      </article>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <section class="col-span-12 xl:col-span-8">
        <div class="overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]" data-testid="suggestion-list">
          <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3">
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">调整建议清单</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">按建议类型筛选，点击“查看依据”展开数据支撑</p>
            </div>
            <span class="text-[9px] text-[#8a99a7]">已显示 {{ visibleItems.length }} / {{ stats?.total ?? 0 }} 条</span>
          </div>

          <div class="flex flex-wrap items-center gap-1 border-b border-[#edf2f7] bg-[#fbfcfd] px-4 py-2">
            <button
              v-for="tab in TABS"
              :key="tab.code || 'ALL'"
              class="rounded px-2.5 py-1 text-[10px]"
              :class="filter.type === tab.code ? 'bg-[#0f5b95] font-medium text-white' : 'text-[#607487] hover:bg-[#eef4f9]'"
              type="button"
              :data-testid="`tab-${tab.code || 'ALL'}`"
              @click="selectTab(tab.code)"
            >
              {{ tab.label }} <span>{{ tabCount(tab.code) }}</span>
            </button>
            <label class="ml-auto flex items-center gap-1 text-[9px] text-[#7d8e9e]">
              关联报告
              <select
                v-model="filter.reportId"
                class="h-7 max-w-[150px] rounded border border-[#d8e3ed] bg-white px-2 text-[10px] text-[#2e485f] outline-none"
                data-testid="report-filter"
                @change="changeReport"
              >
                <option :value="null">全部报告</option>
                <option v-for="report in reportOptions" :key="report.id" :value="report.id">{{ report.reportName }}</option>
              </select>
            </label>
            <label class="flex items-center gap-1 text-[9px] text-[#7d8e9e]">
              状态
              <select
                v-model="filter.status"
                class="h-7 rounded border border-[#d8e3ed] bg-white px-2 text-[10px] text-[#2e485f] outline-none"
                data-testid="status-filter"
                @change="changeStatus"
              >
                <option v-for="option in STATUS_OPTIONS" :key="option.code" :value="option.code">{{ option.label }}</option>
              </select>
            </label>
            <span v-if="reportFilterError" class="text-[9px] text-[#b91c1c]" data-testid="report-filter-error">{{ reportFilterError }}</span>
            <span v-if="!canApprove" class="text-[9px] text-[#96661e]">当前角色不可采纳，仅专业负责人可操作</span>
          </div>

          <p v-if="loading" class="py-6 text-center text-[11px] text-[#7b8b9c]" data-testid="list-loading">加载中…</p>
          <p v-else-if="error" class="px-4 py-3 text-[11px] text-[#b91c1c]" data-testid="list-error">
            {{ error.message }}
            <small v-if="error.traceId">（traceId: {{ error.traceId }}）</small>
          </p>
          <p v-else-if="items.length === 0" class="py-6 text-center text-[11px] text-[#7b8b9c]" data-testid="list-empty">暂无建议</p>
          <ul v-else class="space-y-3 bg-[#f8fafc] p-3">
            <li
              v-for="item in visibleItems"
              :key="item.id"
              class="overflow-hidden rounded-md border border-[#d6e3ee] bg-white"
              data-testid="suggestion-item"
            >
              <div class="p-4">
                <div class="flex items-start justify-between gap-3">
                  <div class="flex flex-wrap items-center gap-2">
                    <span class="rounded-sm border px-1.5 py-0.5 text-[9px] font-medium" :class="typeClass(item.type)">{{ item.type }}</span>
                    <span class="rounded-sm px-1.5 py-0.5 text-[9px] font-medium" :class="priorityClass(item.priority)">{{ item.priority }}优先级</span>
                    <span class="text-[9px] text-[#94a2b0]">建议编号 {{ item.adjNo }}</span>
                  </div>
                  <span class="shrink-0 rounded-sm border px-2 py-0.5 text-[9px] font-medium" :class="statusClass(item.status)" data-testid="item-status">
                    {{ item.status }}
                  </span>
                </div>

                <h4 class="mt-2.5 text-[14px] font-semibold text-[#173650]" data-testid="item-description">{{ item.description }}</h4>

                <div v-if="item.dataTags.length > 0" class="mt-2.5 flex flex-wrap gap-1.5">
                  <span
                    v-for="tag in item.dataTags"
                    :key="tag"
                    class="rounded-sm bg-[#f1f6fa] px-2 py-1 text-[9px] text-[#4a7089]"
                  >
                    {{ tag }}
                  </span>
                </div>

                <div class="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#edf2f6] pt-2.5">
                  <span class="flex flex-wrap gap-3 text-[9px] text-[#8d9aa7]">
                    <span data-testid="item-owner">责任单位：{{ item.owner || '—' }}</span>
                    <span data-testid="item-target-grade">目标年级：{{ item.targetGrade || '—' }}</span>
                    <span data-testid="item-impact">影响范围：{{ item.impact || '—' }}</span>
                  </span>
                  <div class="flex items-center gap-1.5">
                    <button
                      class="rounded border border-[#d4e0ea] px-2.5 py-1 text-[9px] text-[#4b6b83] hover:bg-[#f7fafc]"
                      type="button"
                      data-testid="view-evidence"
                      @click="openEvidence(item.id)"
                    >
                      查看依据
                    </button>
                    <button
                      v-if="canApprove && item.status === '待确认'"
                      class="rounded bg-[#0f5b95] px-2.5 py-1 text-[9px] font-medium text-white hover:bg-[#0b4b7c] disabled:opacity-60"
                      type="button"
                      data-testid="adopt-suggestion"
                      :disabled="adoptingId === item.id"
                      @click="store.adopt(item.id)"
                    >
                      采纳建议
                    </button>
                  </div>
                </div>
              </div>

              <div v-if="expandedId === item.id" class="border-t border-[#dce7f0] bg-[#f7fbfe] px-4 py-3" data-testid="inline-evidence">
                <div class="text-[10px] font-semibold text-[#2c5673]">数据依据与影响分析</div>
                <p v-if="evidenceLoadingId === item.id" class="mt-2 text-[10px] text-[#7b8b9c]">依据加载中…</p>
                <p v-else-if="evidenceError" class="mt-2 text-[10px] text-[#b91c1c]">{{ evidenceError }}</p>
                <template v-else-if="evidenceCache[item.id]">
                  <ul class="mt-2 list-disc space-y-1 pl-4 text-[9px] leading-4 text-[#637789]">
                    <li v-for="(reason, index) in evidenceCache[item.id].accordingTo" :key="index">{{ reason }}</li>
                  </ul>
                  <div class="mt-2 flex flex-wrap items-center gap-3 text-[9px] text-[#718596]">
                    <span>数据依据：{{ evidenceCache[item.id].dataTags.join('、') || '无数据' }}</span>
                    <span v-if="evidenceCache[item.id].confidence !== null">模型置信度 {{ evidenceCache[item.id].confidence }}</span>
                    <a class="text-[#1f6697] hover:underline" href="#" @click.prevent="goAnalysis">打开分析依据</a>
                  </div>
                </template>
              </div>
            </li>
          </ul>
          <div
            v-if="pageCount > 1"
            class="flex items-center justify-between border-t border-[#edf2f7] px-4 py-2.5 text-[9px] text-[#8e9ca9]"
            data-testid="suggestion-pagination"
          >
            <span data-testid="suggestion-page-text">第 {{ page }} / {{ pageCount }} 页 · 共 {{ items.length }} 条</span>
            <div class="flex items-center gap-1.5">
              <button
                class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
                type="button"
                data-testid="suggestion-prev-page"
                :disabled="page <= 1"
                @click="changePage(-1)"
              >
                上一页
              </button>
              <button
                class="rounded border border-[#cfdfea] px-2 py-1 text-[8px] text-[#2c6a91] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
                type="button"
                data-testid="suggestion-next-page"
                :disabled="page >= pageCount"
                @click="changePage(1)"
              >
                下一页
              </button>
            </div>
          </div>
          <p v-if="adoptError" class="px-4 py-2 text-[11px] text-[#b91c1c]" data-testid="adopt-error">
            {{ adoptError.message }}
            <small v-if="adoptError.traceId">（traceId: {{ adoptError.traceId }}）</small>
          </p>
        </div>
      </section>

      <aside class="col-span-12 space-y-4 xl:col-span-4">
        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="suggestion-evidence">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">本轮建议依据</h3>
            </div>
            <span v-if="evidence?.confidence !== null && evidence?.confidence !== undefined" class="rounded-sm bg-[#eef6ff] px-2 py-1 text-[9px] text-[#24638e]">
              置信度 {{ evidence.confidence }}
            </span>
          </div>
          <p v-if="!evidence && !evidenceError" class="mt-3 text-[10px] text-[#7b8b9c]" data-testid="evidence-empty">
            选择建议查看依据
          </p>
          <p v-if="evidenceError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="evidence-error">{{ evidenceError }}</p>
          <template v-else-if="evidence">
            <p class="mt-3 text-[11px] leading-5 text-[#4e667b]" data-testid="evidence-description">{{ evidence.description }}</p>
            <ul class="mt-2 list-disc space-y-1 pl-4 text-[9px] leading-4 text-[#637789]">
              <li v-for="(reason, index) in evidence.accordingTo" :key="index" data-testid="evidence-according-to">{{ reason }}</li>
            </ul>
            <p class="mt-2 text-[9px] text-[#718596]" data-testid="evidence-tags">
              数据依据：{{ evidence.dataTags.length > 0 ? evidence.dataTags.join('、') : '无数据' }}
            </p>
            <p v-if="evidence.confidence !== null" class="mt-1 text-[9px] text-[#718596]" data-testid="evidence-confidence">
              模型置信度：{{ evidence.confidence }}
            </p>
            <button
              class="mt-2 flex items-center gap-1 text-[9px] text-[#1f6697] hover:underline"
              type="button"
              data-testid="evidence-analysis-link"
              @click="goAnalysis"
            >
              查看完整分析依据
              <svg class="ic text-[11px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
            </button>
          </template>
        </article>

        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="adjustment-window">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">评审进度</h3>
            </div>
            <div class="flex items-center gap-2">
              <button
                v-if="canApprove && windowInfo"
                class="rounded border border-[#cfdfea] px-2 py-0.5 text-[8px] text-[#236a9b] hover:bg-[#f6fafc]"
                type="button"
                data-testid="window-restart"
                @click="showRestartConfirm = true"
              >
                重新发起评审
              </button>
              <span class="rounded-sm border border-[#d6e2ec] bg-white px-2 py-0.5 text-[8px] text-[#315c7f]">{{ reviewProgress }}%</span>
            </div>
          </div>
          <template v-if="windowInfo">
            <p class="mt-3 text-[11px] font-medium text-[#324d64]" data-testid="window-name">{{ windowInfo.windowName }}</p>
            <p class="mt-0.5 text-[9px] text-[#8d9aa7]" data-testid="window-period">{{ windowInfo.startDate }} 至 {{ windowInfo.endDate }}</p>
            <p class="mt-1 text-[9px] text-[#8d9aa7]" data-testid="window-current-stage">当前阶段：{{ windowInfo.currentStage }}</p>
            <div class="mt-2 h-1 overflow-hidden rounded-full bg-[#edf2f6]">
              <div class="h-full rounded-full bg-[#c6933c]" :style="{ width: `${reviewProgress}%` }"></div>
            </div>
            <div v-if="windowInfo.stages.length > 0" class="mt-3 space-y-3">
              <div
                v-for="(stage, index) in windowInfo.stages"
                :key="stage.reviewLevel"
                class="flex items-start gap-2.5"
                data-testid="review-stage"
              >
                <span class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded-full text-[9px] font-semibold" :class="stageClass(stage.reviewStatus)">
                  {{ isStageDone(stage.reviewStatus) ? '✓' : index + 1 }}
                </span>
                <div class="min-w-0 flex-1">
                  <div class="flex items-center justify-between gap-2">
                    <span class="text-[10px] font-medium text-[#3c5569]">{{ stage.reviewLevel }}</span>
                    <span class="text-[9px] text-[#8d9aa7]">{{ stage.reviewStatus }}</span>
                  </div>
                  <div class="mt-0.5 text-[9px] text-[#93a1ae]">
                    {{ stage.reviewTime ?? '—' }} · {{ stage.owner ?? '—' }}
                    <template v-if="stage.pendingCount !== null"> · 待确认 {{ stage.pendingCount }} 项</template>
                    <template v-if="stage.operator"> · 审批人 {{ stage.operator }}</template>
                  </div>
                  <p v-if="stage.reviewOpinion" class="mt-0.5 text-[9px] leading-4 text-[#7b8b9c]" data-testid="review-opinion">
                    意见：{{ stage.reviewOpinion }}
                  </p>
                  <div
                    v-if="canApprove && index === currentStageIndex"
                    class="mt-1.5 flex items-center gap-2"
                    data-testid="review-actions"
                  >
                    <button
                      class="rounded border border-[#bfe3d4] bg-[#f2fbf7] px-2 py-0.5 text-[9px] font-medium text-[#177f59] hover:bg-[#e5f6ef]"
                      type="button"
                      data-testid="review-approve"
                      @click="openReview(stage, 'APPROVE')"
                    >
                      通过
                    </button>
                    <button
                      class="rounded border border-[#f0d0d0] bg-[#fdf3f3] px-2 py-0.5 text-[9px] font-medium text-[#b33a3a] hover:bg-[#fdecec]"
                      type="button"
                      data-testid="review-reject"
                      @click="openReview(stage, 'REJECT')"
                    >
                      驳回
                    </button>
                  </div>
                </div>
              </div>
            </div>
            <p v-else class="mt-2 text-[9px] text-[#7b8b9c]">暂无评审阶段信息</p>
          </template>
          <p v-else class="mt-3 text-[9px] text-[#7b8b9c]">评审窗口加载中…</p>
        </article>

        <article class="rounded-md border border-[#dbe5ef] bg-white p-4" data-testid="adjustment-impact">
          <div class="flex items-center justify-between">
            <div class="flex items-center gap-2">
              <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">调整影响评估</h3>
            </div>
            <button class="text-[9px] text-[#246b9b] hover:underline" type="button" data-testid="impact-summary" @click="goReports">查看汇总</button>
          </div>
          <p v-if="impactError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="impact-error">{{ impactError }}</p>
          <template v-else-if="impact">
            <div class="mt-3 grid grid-cols-2 gap-2">
              <div class="rounded-sm border border-[#e4ecf3] bg-[#fbfcfd] p-2.5">
                <div class="text-[9px] text-[#8393a1]">影响课程</div>
                <div class="num mt-1 text-[16px] font-semibold text-[#23445e]"><span data-testid="impact-course-count">{{ impact.affectedCourseCount }}</span> <span class="text-[8px] font-normal text-[#8c9ba9]">门</span></div>
              </div>
              <div class="rounded-sm border border-[#e4ecf3] bg-[#fbfcfd] p-2.5">
                <div class="text-[9px] text-[#8393a1]">覆盖学生</div>
                <div class="num mt-1 text-[16px] font-semibold text-[#23445e]"><span data-testid="impact-student-count">{{ countText(impact.coveredStudentCount) }}</span> <span class="text-[8px] font-normal text-[#8c9ba9]">人</span></div>
              </div>
              <div class="rounded-sm border border-[#e4ecf3] bg-[#fbfcfd] p-2.5">
                <div class="text-[9px] text-[#8393a1]">参与教师</div>
                <div class="num mt-1 text-[16px] font-semibold text-[#23445e]"><span data-testid="impact-teacher-count">{{ countText(impact.participatingTeacherCount) }}</span> <span class="text-[8px] font-normal text-[#8c9ba9]">人</span></div>
              </div>
              <div class="rounded-sm border border-[#e4ecf3] bg-[#fbfcfd] p-2.5">
                <div class="text-[9px] text-[#8393a1]">新增资源</div>
                <div class="num mt-1 text-[16px] font-semibold text-[#23445e]"><span data-testid="impact-resource-count">{{ impact.newResourceCount }}</span> <span class="text-[8px] font-normal text-[#8c9ba9]">项</span></div>
              </div>
            </div>
            <div class="mt-3 space-y-2">
              <div>
                <div class="flex items-center justify-between text-[9px] text-[#6e8294]">
                  <span>课程目标与技能点对齐</span>
                  <span data-testid="impact-skill-alignment">{{ percentText(impact.skillPointAlignmentPercent) }}</span>
                </div>
                <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#edf2f6]">
                  <div class="h-full rounded-full bg-[#2b7dab]" :style="{ width: `${impact.skillPointAlignmentPercent ?? 0}%` }"></div>
                </div>
              </div>
              <div>
                <div class="flex items-center justify-between text-[9px] text-[#6e8294]">
                  <span>教学资源准备度</span>
                  <span data-testid="impact-resource-completeness">{{ percentText(impact.resourceCompletenessPercent) }}</span>
                </div>
                <div class="mt-1 h-1.5 overflow-hidden rounded-full bg-[#edf2f6]">
                  <div class="h-full rounded-full bg-[#4a9a88]" :style="{ width: `${impact.resourceCompletenessPercent ?? 0}%` }"></div>
                </div>
              </div>
            </div>
          </template>
          <p v-else class="mt-3 text-[9px] text-[#7b8b9c]">影响评估加载中…</p>
        </article>
      </aside>
    </section>

    <footer class="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-[#dde6ef] pt-3 text-[9px] text-[#8b99a7]">
      <span>产业数据库与人才需求预测系统 · 专业动态调整建议</span>
      <span>建议结果需经学术委员会审定后方可执行 · {{ targetGradeLabel }}培养方案</span>
    </footer>

    <div
      v-if="showStartReview"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      data-testid="window-start-modal"
      @click.self="showStartReview = false"
    >
      <section class="w-full max-w-[520px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">发起新评审</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">新建评审主题，历史评审记录保留</p>
          </div>
          <button
            class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
            type="button"
            data-testid="window-start-close"
            @click="showStartReview = false"
          >
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" data-testid="window-start-form" @submit.prevent="submitStartReview">
          <label class="text-[10px] font-medium text-[#536b7e]">
            评审主题
            <textarea
              v-model="startForm.windowName"
              class="mt-1.5 w-full resize-none rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[11px] text-[#344d62] outline-none focus:border-[#8fb9d8]"
              rows="3"
              maxlength="128"
              placeholder="如：课程内容更新（团队协作）：岗位需求上升且课程未覆盖，建议优先新增相关技能点"
              data-testid="window-start-name"
            ></textarea>
          </label>
          <div class="mt-3 grid grid-cols-2 gap-3">
            <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
              开始日期
              <input
                v-model="startForm.startDate"
                class="h-8 rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none"
                type="date"
                data-testid="window-start-date"
              />
            </label>
            <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
              结束日期
              <input
                v-model="startForm.endDate"
                class="h-8 rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none"
                type="date"
                data-testid="window-start-end"
              />
            </label>
          </div>
          <p class="mt-3 rounded-sm bg-[#f6fafc] px-2.5 py-2 text-[9px] leading-4 text-[#6f8394]">
            提交后将创建一个新的评审窗口，并从“系初审”开始四级评审；原评审记录保留在系统中。
          </p>
          <p v-if="startError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="window-start-error">{{ startError }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button
              class="h-8 rounded border border-[#d7e2ec] bg-white px-3 text-[11px] text-[#4c6579] hover:bg-[#f6fafc]"
              type="button"
              data-testid="window-start-cancel"
              @click="showStartReview = false"
            >
              取消
            </button>
            <button
              class="h-8 rounded bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d] disabled:opacity-60"
              type="submit"
              :disabled="starting"
              data-testid="window-start-submit"
            >
              {{ starting ? '发起中…' : '发起评审' }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <div
      v-if="showRestartConfirm"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      data-testid="window-restart-modal"
      @click.self="showRestartConfirm = false"
    >
      <section class="w-full max-w-[420px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <h3 class="text-[14px] font-semibold text-[#17344f]">重新发起评审</h3>
          <button
            class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
            type="button"
            data-testid="window-restart-close"
            @click="showRestartConfirm = false"
          >
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <div class="p-5">
          <p class="text-[11px] leading-5 text-[#536b7e]">
            将清空当前四级评审的审批人、意见与时间，并从“系初审”重新开始。此操作不可撤销。
          </p>
          <p v-if="restartError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="window-restart-error">{{ restartError }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button
              class="h-8 rounded border border-[#d7e2ec] bg-white px-3 text-[11px] text-[#4c6579] hover:bg-[#f6fafc]"
              type="button"
              data-testid="window-restart-cancel"
              @click="showRestartConfirm = false"
            >
              取消
            </button>
            <button
              class="h-8 rounded bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d] disabled:opacity-60"
              type="button"
              data-testid="window-restart-confirm"
              :disabled="restarting"
              @click="restartReview"
            >
              {{ restarting ? '处理中…' : '确认重新发起' }}
            </button>
          </div>
        </div>
      </section>
    </div>

    <div
      v-if="reviewTarget"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      data-testid="review-modal"
      @click.self="closeReview"
    >
      <section class="w-full max-w-[440px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">
              {{ reviewTarget.action === 'APPROVE' ? '通过评审' : '驳回评审' }}
            </h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">{{ reviewTarget.stageName }}</p>
          </div>
          <button
            class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
            type="button"
            data-testid="review-close"
            @click="closeReview"
          >
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" data-testid="review-form" @submit.prevent="submitReview">
          <label class="text-[10px] font-medium text-[#536b7e]">
            评审意见
            <span v-if="reviewTarget.action === 'REJECT'" class="text-[#b33a3a]">（驳回必填）</span>
          </label>
          <textarea
            v-model="reviewOpinion"
            class="mt-1.5 w-full resize-none rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[11px] text-[#344d62] outline-none focus:border-[#8fb9d8]"
            rows="4"
            maxlength="500"
            :placeholder="reviewTarget.action === 'REJECT' ? '请填写驳回原因' : '可选填写评审意见'"
            data-testid="review-opinion-input"
          ></textarea>
          <p v-if="reviewError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="review-error">{{ reviewError }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button
              class="h-8 rounded border border-[#d7e2ec] bg-white px-3 text-[11px] text-[#4c6579] hover:bg-[#f6fafc]"
              type="button"
              data-testid="review-cancel"
              @click="closeReview"
            >
              取消
            </button>
            <button
              class="h-8 rounded bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d] disabled:opacity-60"
              type="submit"
              :disabled="reviewing"
              data-testid="review-submit"
            >
              {{ reviewing ? '提交中…' : reviewTarget.action === 'APPROVE' ? '确认通过' : '确认驳回' }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <div
      v-if="showWizard"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/40 p-6"
      data-testid="wizard-modal"
      @click.self="showWizard = false"
    >
      <section class="w-full max-w-[520px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">生成专业动态调整建议</h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">{{ wizardSubtitle }}</p>
          </div>
          <button
            class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
            type="button"
            data-testid="wizard-close"
            @click="showWizard = false"
          >
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" data-testid="wizard-form" @submit.prevent="submitGenerate">
          <div class="space-y-3">
            <div>
              <label class="text-[10px] font-medium text-[#536b7e]">目标课程体系</label>
              <div class="mt-1.5 grid grid-cols-2 gap-2">
                <select v-model="selectedYear" class="h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[11px] text-[#344d62] outline-none" data-testid="wizard-system-year">
                  <option v-for="year in academicYears" :key="year" :value="year">{{ year }} 学年</option>
                </select>
                <select v-model="selectedVersion" class="h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[11px] text-[#344d62] outline-none" data-testid="wizard-system-version">
                  <option v-for="version in versions" :key="version" :value="version">{{ version }}</option>
                </select>
              </div>
            </div>
            <div>
              <label class="text-[10px] font-medium text-[#536b7e]">分析依据周期</label>
              <select v-model="periodSelection" class="mt-1.5 h-8 w-full rounded border border-[#d7e2ec] bg-white px-2.5 text-[11px] text-[#344d62] outline-none" data-testid="wizard-period">
                <option v-for="option in periodOptions" :key="option.value" :value="option.value">{{ option.label }}</option>
              </select>
            </div>
            <div>
              <label class="text-[10px] font-medium text-[#536b7e]">建议范围</label>
              <div class="mt-1.5 grid grid-cols-2 gap-2">
                <label
                  v-for="scope in SCOPES"
                  :key="scope.code"
                  class="flex items-center gap-2 rounded border border-[#d7e2ec] bg-[#f9fbfd] px-2.5 py-2 text-[10px] text-[#4c6579]"
                  :class="{ 'border-[#b9d7ef] bg-[#eaf4fd]': wizard.scopes.includes(scope.code) }"
                >
                  <input
                    v-model="wizard.scopes"
                    class="accent-[#0f5b96]"
                    type="checkbox"
                    :value="scope.code"
                    :data-testid="`wizard-scope-${scope.code}`"
                  />
                  {{ scope.label }}
                </label>
              </div>
            </div>
            <div>
              <label class="text-[10px] font-medium text-[#536b7e]">补充说明</label>
              <textarea
                v-model="wizard.remark"
                class="mt-1.5 w-full rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[10px] text-[#344d62] outline-none"
                data-testid="wizard-remark"
                rows="3"
                placeholder="例如：优先考虑 AI 协同开发与数据治理方向，兼顾现有师资结构"
              />
            </div>
          </div>

          <p v-if="systemError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="wizard-system-error">{{ systemError }}</p>
          <p v-if="wizardError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="wizard-error">{{ wizardError }}</p>
          <p v-if="estimateError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="wizard-estimate-error">
            {{ estimateError.message }}
            <small v-if="estimateError.traceId">（traceId: {{ estimateError.traceId }}）</small>
          </p>

          <div class="mt-4 flex flex-wrap items-center justify-between gap-2 rounded-sm bg-[#f4f8fc] px-3 py-2 text-[9px] text-[#718596]">
            <span data-testid="wizard-estimate">
              <template v-if="estimating">预估中…</template>
              <template v-else-if="estimate">预计生成 {{ estimate.estimatedCount }} 条建议，耗时约 {{ estimate.estimatedDurationSeconds }} 秒</template>
              <template v-else>完善条件后自动预估建议条数与耗时</template>
            </span>
            <span v-if="estimate" data-testid="wizard-sample">样本 {{ estimate.sampleSize.toLocaleString() }} 条</span>
          </div>

          <div class="mt-4 flex justify-end gap-2">
            <button
              class="h-8 rounded border border-[#d3dfe9] px-4 text-[10px] text-[#5e7284] hover:bg-[#f7fafc]"
              type="button"
              data-testid="wizard-cancel"
              @click="showWizard = false"
            >
              取消
            </button>
            <button
              class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
              type="submit"
              data-testid="wizard-generate"
              :disabled="generating"
            >
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-magic-stick-3-linear" /></svg>
              开始生成
            </button>
          </div>
        </form>

        <p v-if="task" class="px-5 pb-3 text-[10px] text-[#1d4ed8]" data-testid="task-progress">
          任务 {{ task.taskId }}：{{ task.status }} · {{ task.progressPercent }}% {{ task.message }}
        </p>
        <p v-if="taskError" class="px-5 pb-3 text-[10px] text-[#b91c1c]" data-testid="task-error">{{ taskError.message }}</p>
      </section>
    </div>
  </div>
</template>
