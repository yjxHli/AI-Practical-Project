<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import ExportActions from '../components/ExportActions.vue'
import { downloadReportExport, type ExportFormat } from '../api/exports'
import {
  type ReportFormat,
  type ReportItem,
  type ReportReviewAction,
  type ReportSourceType,
  type ReportTemplateType,
  type ReportVersionTag,
  type ReviewStage
} from '../api/reports'
import { fetchSuggestions, type SuggestionItem } from '../api/suggestions'
import { hasPermission, ROLES } from '../composables/usePermission'
import { useAuthStore } from '../stores/auth'
import { useReportStore } from '../stores/report'

/**
 * 报告与成果页：年度报告主卡、年度统计卡与关键结论、年度报告库、近三年建设成效、
 * 评审与发布流程、成果台账，以及报告编制（模板生成/上传归档）与在线阅读。
 * 数据分析员可编制；审计员及其他只读角色无修改入口。
 * Implements: spec.md#REQ-26、REQ-58~62、AC-32、AC-60~64；plan.md#3.1 /reports。
 */

const router = useRouter()
const store = useReportStore()
const auth = useAuthStore()

const {
  reports,
  listLoading,
  listError,
  detail,
  detailLoading,
  detailError,
  annualStats,
  annualLoading,
  annualError,
  conclusionGenerating,
  conclusionError,
  threeYear,
  threeYearLoading,
  threeYearError,
  achievements,
  achievementLoading,
  achievementError,
  reviewProgress,
  opinions,
  reviewSubmitting,
  reviewActionError,
  reviewInitiating,
  reviewInitError,
  opinionSaving,
  opinionError,
  creating,
  createError
} = storeToRefs(store)

const currentYear = new Date().getFullYear()

const TEMPLATE_OPTIONS: Array<{ code: ReportTemplateType; label: string }> = [
  { code: 'ANNUAL', label: '年度汇总报告' },
  { code: 'QUARTER_ANALYSIS', label: '季度岗位与技能热度分析报告' },
  { code: 'SUGGESTION', label: '专业动态调整建议报告' },
  { code: 'WHITEPAPER', label: '课程体系与技能图谱白皮书' }
]

/** 仅数据分析员可编制报告；其余角色只读。 */
const canCompose = computed(() => auth.user?.role === ROLES.DATA_ANALYST)
/** 审计员只读：不展示专家意见录入。 */
const canComment = computed(() => auth.user?.role !== ROLES.AUDITOR)

/** 报告评审操作入口：按阶段权限点显隐，具体权限由后端精确校验。 */
function canReviewStage(index: number): boolean {
  const source = { role: auth.user?.role ?? null, permissions: auth.permissions }
  if (index === 0) {
    return hasPermission(source, '报告编制') || hasPermission(source, '报告审阅')
  }
  if (index === 2) {
    return hasPermission(source, '报告审阅') || hasPermission(source, '评审意见')
  }
  return hasPermission(source, '报告审阅')
}
const currentReviewStageIndex = computed(() => {
  const stages = reviewProgress.value?.stages ?? []
  return stages.findIndex((stage) => !isReviewDone(stage.reviewStatus))
})

function isReviewDone(status: string): boolean {
  return status.includes('通过') || status.includes('完成')
}

/** 年度报告主卡：优先使用已打开的详情，否则取报告库首条（最近生成）。 */
const heroReport = computed(() => detail.value ?? reports.value[0] ?? null)
const reportCount = computed(() => reports.value.length)
const publishedCount = computed(
  () => reports.value.filter((report) => report.status === 'PUBLISHED').length
)
const reviewingCount = computed(
  () => reports.value.filter((report) => report.status === 'REVIEWING').length
)
const ledgerAverage = computed(() => {
  const values = achievements.value
    .map((item) => item.progressPct)
    .filter((value): value is number => value !== null && value !== undefined)
  if (values.length === 0) {
    return null
  }
  return values.reduce((sum, value) => sum + value, 0) / values.length
})

const detailOpen = ref(false)
const heroExporting = ref(false)
const heroExportError = ref('')
const libraryDownloading = ref<number | null>(null)
const libraryError = ref('')

const compose = reactive({
  reportName: '',
  format: 'PDF' as ReportFormat,
  versionTag: 'BRIEFING' as ReportVersionTag,
  sourceType: 'TEMPLATE' as ReportSourceType,
  templateType: 'ANNUAL' as ReportTemplateType,
  coverPeriod: '',
  pageCount: 12,
  summary: '',
  fileName: '',
  fileContentBase64: '',
  suggestionIds: [] as number[]
})
const composeError = ref('')
const pendingSuggestions = ref<SuggestionItem[]>([])
const suggestionOptionsError = ref('')

const opinion = reactive({ expertName: '', opinionText: '' })
const opinionFormError = ref('')

const reportReviewTarget = ref<{ stageName: string; action: ReportReviewAction } | null>(null)
const reportReviewOpinion = ref('')
const reportReviewFormError = ref('')

/** 近三年分组柱状图 + 覆盖率折线的几何数据（对齐原型 640x250 画布）。 */
const chart = computed(() => {
  const points = threeYear.value?.years ?? []
  const left = 52
  const right = 620
  const top = 24
  const bottom = 220
  const height = bottom - top
  const maxCourse = Math.max(...points.map((item) => item.updatedCourseCount ?? 0), 1)
  const maxPractice = Math.max(...points.map((item) => item.newPracticeProjectCount ?? 0), 1)
  /** 两组柱共用同一纵轴刻度，避免不同量纲造成视觉误导。 */
  const maxValue = Math.max(maxCourse, maxPractice)
  if (points.length === 0) {
    return { left, right, top, bottom, maxValue, groups: [], linePoints: '' }
  }
  const groupWidth = (right - left) / points.length
  const barWidth = 24
  const groups = points.map((item, index) => {
    const center = left + groupWidth * (index + 0.5)
    const updated = item.updatedCourseCount ?? 0
    const practice = item.newPracticeProjectCount ?? 0
    const updatedHeight = (updated / maxValue) * height
    const practiceHeight = (practice / maxValue) * height
    const coverage = item.skillPointCoveragePercent
    return {
      year: item.year,
      updated,
      practice,
      center,
      xUpdated: center - barWidth - 6,
      xPractice: center + 6,
      barWidth,
      yUpdated: bottom - updatedHeight,
      hUpdated: updatedHeight,
      yPractice: bottom - practiceHeight,
      hPractice: practiceHeight,
      pointY: coverage === null || coverage === undefined ? null : bottom - (coverage / 100) * height,
      coverage
    }
  })
  const linePoints = groups
    .filter((group) => group.pointY !== null)
    .map((group) => `${group.center},${group.pointY}`)
    .join(' ')
  return { left, right, top, bottom, maxValue, groups, linePoints }
})

function messageOf(cause: unknown): string {
  return cause instanceof Error ? cause.message : '加载失败，请稍后重试'
}

function percentText(value: number | null): string {
  return value === null || value === undefined ? '无数据' : `${value.toFixed(1)}%`
}

function countText(value: number | null): string {
  return value === null || value === undefined ? '无数据' : String(value)
}

function sizeText(size: number | null): string {
  if (size === null || size === undefined) {
    return '无数据'
  }
  if (size < 1024) {
    return `${size} B`
  }
  if (size < 1024 * 1024) {
    return `${(size / 1024).toFixed(1)} KB`
  }
  return `${(size / (1024 * 1024)).toFixed(1)} MB`
}

function dateText(value: string | null | undefined): string {
  return value ? value.slice(0, 10) : '—'
}

/** 从支撑指标文案中提取百分比，用于结论行进度条；无可提取值时返回 null。 */
function metricPercent(text: string): number | null {
  const matched = text.match(/(\d+(?:\.\d+)?)%/)
  if (!matched) {
    return null
  }
  return Math.min(100, Number(matched[1]))
}

function jumpTo(anchor: string): void {
  document.getElementById(anchor)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
}

function saveBlob(blob: Blob, fileName: string): void {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  link.click()
  URL.revokeObjectURL(url)
}

async function downloadHero(): Promise<void> {
  const target = heroReport.value
  if (!target) {
    heroExportError.value = '暂无可导出的报告'
    return
  }
  heroExporting.value = true
  heroExportError.value = ''
  try {
    const blob = await downloadReportExport(target.id, 'pdf')
    saveBlob(blob, `${target.reportCode}.pdf`)
  } catch (cause) {
    heroExportError.value = messageOf(cause)
  } finally {
    heroExporting.value = false
  }
}

/** 报告库行内下载：按报告自身格式请求导出流，失败显式提示。 */
async function downloadLibraryItem(report: ReportItem): Promise<void> {
  if (libraryDownloading.value !== null) {
    return
  }
  libraryDownloading.value = report.id
  libraryError.value = ''
  const format: ExportFormat = report.format === 'EXCEL' ? 'excel' : 'pdf'
  try {
    const blob = await downloadReportExport(report.id, format)
    saveBlob(blob, `${report.reportCode}.${format === 'pdf' ? 'pdf' : 'xlsx'}`)
  } catch (cause) {
    libraryError.value = messageOf(cause)
  } finally {
    libraryDownloading.value = null
  }
}

function onFileChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  if (!file) {
    compose.fileName = ''
    compose.fileContentBase64 = ''
    return
  }
  compose.fileName = file.name
  const reader = new FileReader()
  reader.onload = () => {
    const result = String(reader.result ?? '')
    compose.fileContentBase64 = result.includes(',') ? result.slice(result.indexOf(',') + 1) : result
  }
  reader.readAsDataURL(file)
}

async function submitCompose(): Promise<void> {
  composeError.value = ''
  if (!compose.reportName.trim()) {
    composeError.value = '请填写报告名称'
    return
  }
  if (compose.sourceType === 'UPLOAD' && !compose.fileContentBase64) {
    composeError.value = '请选择要归档的报告文件'
    return
  }
  const created = await store.create({
    reportName: compose.reportName.trim(),
    format: compose.format,
    versionTag: compose.versionTag,
    sourceType: compose.sourceType,
    templateType: compose.sourceType === 'TEMPLATE' ? compose.templateType : undefined,
    coverPeriod: compose.coverPeriod.trim() || undefined,
    pageCount: compose.pageCount,
    summary: compose.summary.trim() || undefined,
    year: compose.sourceType === 'TEMPLATE' ? currentYear : undefined,
    fileName: compose.sourceType === 'UPLOAD' ? compose.fileName : undefined,
    fileContentBase64: compose.sourceType === 'UPLOAD' ? compose.fileContentBase64 : undefined,
    suggestionIds: [...compose.suggestionIds]
  })
  if (created) {
    compose.reportName = ''
    compose.summary = ''
    compose.fileName = ''
    compose.fileContentBase64 = ''
    compose.suggestionIds = []
  }
}

/** 报告编制可关联的建议：加载全部待确认建议供手动多选。 */
async function loadPendingSuggestions(): Promise<void> {
  try {
    const list = await fetchSuggestions({ status: 'PENDING' })
    pendingSuggestions.value = list.items
  } catch (cause) {
    suggestionOptionsError.value = messageOf(cause)
  }
}

async function selectReport(id: number): Promise<void> {
  await store.loadDetail(id)
  detailOpen.value = true
}

async function openHero(): Promise<void> {
  if (!heroReport.value) {
    return
  }
  if (detail.value?.id !== heroReport.value.id) {
    await store.loadDetail(heroReport.value.id)
  }
  detailOpen.value = true
}

async function submitOpinion(): Promise<void> {
  opinionFormError.value = ''
  if (!opinion.expertName.trim()) {
    opinionFormError.value = '请填写专家姓名'
    return
  }
  if (!opinion.opinionText.trim()) {
    opinionFormError.value = '请填写评审意见'
    return
  }
  if (!detail.value) {
    return
  }
  const saved = await store.addOpinion(detail.value.id, {
    expertName: opinion.expertName.trim(),
    opinionText: opinion.opinionText.trim()
  })
  if (saved) {
    opinion.expertName = ''
    opinion.opinionText = ''
  }
}

async function startReportReview(): Promise<void> {
  if (!detail.value) {
    return
  }
  await store.initiateReview(detail.value.id)
}

function openReportReview(stage: ReviewStage, action: ReportReviewAction): void {
  reportReviewTarget.value = { stageName: stage.reportReviewStage, action }
  reportReviewOpinion.value = ''
  reportReviewFormError.value = ''
}

function closeReportReview(): void {
  if (reviewSubmitting.value) {
    return
  }
  reportReviewTarget.value = null
  reportReviewOpinion.value = ''
  reportReviewFormError.value = ''
}

async function submitReportReviewAction(): Promise<void> {
  if (!reportReviewTarget.value || !detail.value) {
    return
  }
  const opinionText = reportReviewOpinion.value.trim()
  if (reportReviewTarget.value.action === 'REJECT' && !opinionText) {
    reportReviewFormError.value = '驳回须填写评审意见'
    return
  }
  const ok = await store.reviewReport(detail.value.id, {
    action: reportReviewTarget.value.action,
    opinion: opinionText
  })
  if (ok) {
    reportReviewTarget.value = null
    reportReviewOpinion.value = ''
    reportReviewFormError.value = ''
  } else {
    reportReviewFormError.value = reviewActionError.value?.message ?? '评审操作失败'
  }
}

function goConclusion(jumpRef: string): void {
  void router.push(jumpRef || '/analysis')
}

/** 报告库导出：指定报告 PDF/Excel，内容与正文/指标一致（REQ-73）。 */
function exportReport(format: ExportFormat): Promise<Blob> {
  if (!detail.value) {
    return Promise.reject(new Error('请先选择报告'))
  }
  return downloadReportExport(detail.value.id, format)
}

onMounted(async () => {
  void store.loadAnnualStats(currentYear)
  void store.loadThreeYear()
  void store.loadAchievements(currentYear)
  void loadPendingSuggestions()
  await store.loadList()
  const first = reports.value[0]
  if (first) {
    await store.loadDetail(first.id)
  }
})
</script>

<template>
  <div class="app-page mx-auto w-full max-w-[1560px] px-6 py-5 pb-8" data-testid="reports-view">
    <section class="flex flex-wrap items-start justify-between gap-4">
      <div>
        <div class="flex items-center gap-2 text-[10px] text-[#687e92]">
          <span class="rounded-sm bg-[#eaf3fc] px-2 py-1 font-medium text-[#195d91]">成果输出</span>
          <span>汇总报告 · 年度建议 · 建设成效 · 评审留痕</span>
        </div>
        <h2 class="mt-2.5 text-[25px] font-semibold tracking-tight text-[#112a45]">报告与成果</h2>
        <p class="mt-1.5 text-[12px] text-[#6a7d90]">
          面向审计员，汇总产业人才需求分析、专业动态调整建议及年度建设成果。
        </p>
      </div>
      <div class="flex items-center gap-2">
        <button
          class="flex h-8 items-center gap-1.5 rounded-md bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d] disabled:cursor-not-allowed disabled:opacity-60"
          type="button"
          data-testid="export-briefing-report"
          :disabled="heroExporting || !heroReport"
          @click="downloadHero"
        >
          <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-export-linear" /></svg>
          {{ heroExporting ? '导出中…' : '导出汇总报告' }}
        </button>
      </div>
    </section>
    <p
      v-if="heroExportError"
      class="mt-2 text-[11px] text-[#b91c1c]"
      data-testid="export-briefing-error"
    >
      {{ heroExportError }}
    </p>

    <section
      v-if="heroReport"
      id="report-card"
      class="mt-4 grid grid-cols-12 overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-[0_1px_3px_rgba(15,40,70,0.05)]"
      data-testid="annual-report-card"
    >
      <div class="relative col-span-12 min-h-[240px] overflow-hidden bg-[#0c3d66] p-5 text-white md:col-span-3">
        <div class="absolute -right-14 -top-14 h-52 w-52 rounded-full border border-white/10"></div>
        <div class="absolute -bottom-20 -left-10 h-52 w-52 rounded-full border border-white/10"></div>
        <div class="absolute bottom-8 right-4 opacity-10">
          <svg class="ic text-[92px] text-[#8ed2ff]" aria-hidden="true"><use href="#i-document-text-bold-duotone" /></svg>
        </div>
        <div class="relative flex h-full flex-col justify-between">
          <div>
            <div class="flex items-center justify-between">
              <span class="text-[9px] tracking-[0.18em] text-[#8bb7d8]">ANNUAL REPORT</span>
              <span class="text-[10px] font-semibold text-[#cbe7ff]">{{ annualStats?.year ?? currentYear }}</span>
            </div>
            <div class="mt-8 text-[9px] tracking-[0.1em] text-[#8db4d1]">长三角软件和信息技术产业</div>
            <h3 class="mt-2 text-[20px] font-semibold leading-7">
              人才需求与<br />专业建设分析报告
            </h3>
            <div class="mt-4 h-px w-12 bg-[#6ba7cd]"></div>
            <p class="mt-3 text-[9px] leading-4 text-[#9fc1d8]">数据周期 {{ heroReport.coverPeriod ?? '—' }}</p>
          </div>
          <div class="mt-5 flex items-center justify-between text-[8px] text-[#89aec8]">
            <span>南京工业职业技术大学</span>
            <span>编制日期 {{ dateText(heroReport.createdAt) }}</span>
          </div>
        </div>
      </div>
      <div class="col-span-12 p-5 md:col-span-9">
        <div class="flex flex-wrap items-start justify-between gap-3">
          <div>
            <div class="flex flex-wrap items-center gap-2">
              <span
                class="rounded-sm border px-1.5 py-0.5 text-[9px] font-medium"
                :class="heroReport.status === 'PUBLISHED'
                  ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                  : 'border-[#f0ddb8] bg-[#fff9ed] text-[#96661e]'"
              >
                {{ heroReport.statusLabel }}
              </span>
              <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[9px] text-[#3e6c8c]">
                {{ heroReport.versionLabel }}
              </span>
              <span class="text-[9px] text-[#8c9aa8]">报告编号 {{ heroReport.reportCode }}</span>
            </div>
            <h3 class="mt-2 text-[20px] font-semibold text-[#173650]">{{ heroReport.reportName }}</h3>
            <p class="mt-1.5 max-w-[780px] text-[10px] leading-5 text-[#667c8e]">
              {{ heroReport.summary ?? '暂无摘要' }}
            </p>
          </div>
          <div class="flex gap-1.5">
            <button
              class="flex h-8 items-center gap-1.5 rounded border border-[#cfdce7] bg-white px-3 text-[10px] text-[#3d617b] hover:bg-[#f7fafc]"
              type="button"
              data-testid="hero-read"
              @click="openHero"
            >
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-book-linear" /></svg>
              在线阅读
            </button>
            <button
              class="flex h-8 items-center gap-1.5 rounded border border-[#e6cfae] bg-[#fffbf3] px-3 text-[10px] font-medium text-[#8a6524] hover:bg-[#fff6e6]"
              type="button"
              data-testid="hero-review"
              @click="jumpTo('report-review')"
            >
              录入评审意见
            </button>
            <button
              class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-3 text-[10px] font-medium text-white hover:bg-[#0b4a7a]"
              type="button"
              data-testid="hero-download"
              :disabled="heroExporting"
              @click="downloadHero"
            >
              <svg class="ic text-[13px]" aria-hidden="true"><use href="#i-download-minimalistic-linear" /></svg>
              下载 PDF
            </button>
          </div>
        </div>
        <div class="mt-4 grid grid-cols-4 gap-2.5">
          <div class="rounded-sm border border-[#e5edf4] bg-[#f9fbfd] px-3 py-2.5">
            <div class="text-[8.5px] text-[#8797a6]">报告页数</div>
            <div class="num mt-1 text-[14px] font-semibold text-[#26455d]">{{ countText(heroReport.pageCount) }} 页</div>
          </div>
          <div class="rounded-sm border border-[#e5edf4] bg-[#f9fbfd] px-3 py-2.5">
            <div class="text-[8.5px] text-[#8797a6]">覆盖周期</div>
            <div class="text-[12px] font-semibold text-[#26455d]">{{ heroReport.coverPeriod ?? '—' }}</div>
          </div>
          <div class="rounded-sm border border-[#e5edf4] bg-[#f9fbfd] px-3 py-2.5">
            <div class="text-[8.5px] text-[#8797a6]">生成时间</div>
            <div class="text-[12px] font-semibold text-[#26455d]">{{ dateText(heroReport.createdAt) }}</div>
          </div>
          <div class="rounded-sm border border-[#e5edf4] bg-[#f9fbfd] px-3 py-2.5">
            <div class="text-[8.5px] text-[#8797a6]">评审状态</div>
            <div
              class="text-[12px] font-semibold"
              :class="heroReport.status === 'PUBLISHED' ? 'text-[#177f59]' : 'text-[#9a6a28]'"
            >
              {{ heroReport.statusLabel }}
            </div>
          </div>
        </div>
        <div class="mt-3 flex flex-wrap items-center justify-between gap-2 border-t border-[#edf2f6] pt-3">
          <div class="flex items-center gap-2">
            <div class="flex -space-x-1.5">
              <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#dbeafe] text-[7px] text-[#205b8e]">王</span>
              <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#dcfce7] text-[7px] text-[#237451]">李</span>
              <span class="grid h-5 w-5 place-items-center rounded-full border border-white bg-[#fef3c7] text-[7px] text-[#946312]">周</span>
            </div>
            <span class="text-[9px] text-[#718596]">{{ countText(reviewProgress?.expertCount ?? 0) }} 位评审人已查看</span>
          </div>
          <span class="flex items-center gap-1 text-[9px] text-[#718596]">
            <svg class="ic text-[12px] text-[#2c7e68]" aria-hidden="true"><use href="#i-shield-check-linear" /></svg>
            数据已脱敏 · 支持外部只读访问
          </span>
        </div>
      </div>
    </section>

    <section id="annual-stats" class="mt-4" data-testid="annual-stats">
      <p v-if="annualLoading" class="py-6 text-center text-[11px] text-[#7b8b9c]" data-testid="annual-loading">加载中…</p>
      <p
        v-else-if="annualError"
        class="rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]"
        data-testid="annual-error"
      >
        {{ annualError.message }}
      </p>
      <div v-else class="grid grid-cols-2 gap-3.5 xl:grid-cols-4">
        <div class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">年度汇总报告</span>
            <svg class="ic text-[18px] text-[#2d78aa]" aria-hidden="true"><use href="#i-document-text-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
            <span data-testid="annual-report-count">{{ reportCount }}</span>
            <span class="ml-1 text-[10px] font-normal text-[#8191a2]">份</span>
          </div>
          <div class="mt-1 text-[10px] text-[#8c9ba9]">已发布 {{ publishedCount }} · 评审中 {{ reviewingCount }}</div>
        </div>
        <div class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">调整建议执行率</span>
            <svg class="ic text-[18px] text-[#218376]" aria-hidden="true"><use href="#i-diagram-up-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="annual-suggestion-rate">
            {{ percentText(annualStats?.suggestionExecution.percent ?? null) }}
          </div>
          <div class="mt-1 text-[10px] text-[#16815b]">
            {{ annualStats?.suggestionExecution.numerator ?? '—' }}/{{ annualStats?.suggestionExecution.denominator ?? '—' }}
            项已执行
          </div>
        </div>
        <div class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">课程更新完成率</span>
            <svg class="ic text-[18px] text-[#5b6db7]" aria-hidden="true"><use href="#i-book-2-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]" data-testid="annual-course-rate">
            {{ percentText(annualStats?.courseUpdateCompletion.percent ?? null) }}
          </div>
          <div class="mt-1 text-[10px] text-[#8c9ba9]">
            {{ annualStats?.courseUpdateCompletion.numerator ?? '—' }}/{{ annualStats?.courseUpdateCompletion.denominator ?? '—' }}
            门课程已完成更新
          </div>
        </div>
        <div class="rounded-md border border-[#dce5ef] bg-white p-4">
          <div class="flex items-center justify-between">
            <span class="text-[11px] text-[#677b8f]">实践项目成果</span>
            <svg class="ic text-[18px] text-[#b17b2b]" aria-hidden="true"><use href="#i-folder-with-files-bold-duotone" /></svg>
          </div>
          <div class="num mt-2 text-[26px] font-semibold text-[#122d49]">
            <span data-testid="annual-practice">{{ countText(annualStats?.practiceProject.yearlyCompleted ?? null) }}</span>
            <span class="ml-1 text-[10px] font-normal text-[#8191a2]">个</span>
          </div>
          <div class="mt-1 text-[10px] text-[#8c9ba9]">
            累计 {{ countText(annualStats?.practiceProject.cumulative ?? null) }} 个 ·
            <span data-testid="annual-resource">资源完备度 {{ percentText(annualStats?.practiceProject.resourceCompletenessPercent ?? null) }}</span>
          </div>
        </div>
      </div>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <article
        id="annual-conclusions"
        class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-8"
        data-testid="annual-conclusions"
      >
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">年度关键结论</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">产业需求、技能结构与专业建设的核心判断</p>
            </div>
          </div>
          <div class="flex items-center gap-3">
            <button
              v-if="canCompose"
              class="flex items-center gap-1 rounded border border-[#cfdfea] px-2 py-1 text-[9px] text-[#236a9b] hover:bg-[#f6fafc] disabled:cursor-not-allowed disabled:opacity-60"
              type="button"
              data-testid="annual-conclusion-generate"
              :disabled="conclusionGenerating"
              @click="store.generateConclusions(currentYear)"
            >
              {{ conclusionGenerating ? '生成中…' : '生成关键结论' }}
            </button>
            <button
              class="flex items-center gap-1 text-[9px] text-[#236a9b] hover:underline"
              type="button"
              @click="goConclusion('/analysis')"
            >
              查看分析依据<svg class="ic text-[11px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
            </button>
          </div>
        </div>
        <p
          v-if="conclusionError"
          class="mt-2 rounded-sm bg-[#fff7f5] px-3 py-2 text-[10px] text-[#b91c1c]"
          data-testid="annual-conclusion-error"
        >
          {{ conclusionError.message }}
        </p>
        <div class="mt-3 divide-y divide-[#edf2f6]">
          <div
            v-for="(item, index) in annualStats?.conclusions ?? []"
            :key="index"
            class="flex items-start gap-3 py-3"
            data-testid="annual-conclusion"
          >
            <div
              class="grid h-8 w-8 shrink-0 place-items-center rounded text-[9px] font-semibold"
              :class="[
                'bg-[#eaf4fc] text-[#1b6498]',
                'bg-[#eaf7f4] text-[#1d7f70]',
                'bg-[#fff8ea] text-[#96661e]',
                'bg-[#f1f0fa] text-[#5a5ca5]'
              ][index % 4]"
            >
              {{ String(index + 1).padStart(2, '0') }}
            </div>
            <div class="min-w-0 flex-1">
              <div class="flex flex-wrap items-center justify-between gap-2">
                <h4 class="text-[11px] font-semibold text-[#2b4a61]">{{ item.conclusion }}</h4>
                <span class="num rounded-sm bg-[#eaf7f1] px-2 py-0.5 text-[9px] font-medium text-[#1a7d5b]">
                  {{ item.supportMetric }}
                </span>
              </div>
              <div class="mt-2 h-1 overflow-hidden rounded-full bg-[#edf2f6]">
                <div
                  class="h-full rounded-full"
                  :class="['bg-[#2f7dab]', 'bg-[#258e7e]', 'bg-[#c08b42]', 'bg-[#6b6db2]'][index % 4]"
                  :style="{ width: `${metricPercent(item.supportMetric) ?? 0}%` }"
                ></div>
              </div>
              <button
                class="mt-2 text-[9px] text-[#236a9b] hover:underline"
                type="button"
                data-testid="annual-conclusion-link"
                @click="goConclusion(item.jumpRef)"
              >
                查看分析依据
              </button>
            </div>
          </div>
        </div>
        <p
          v-if="!annualLoading && !annualError && (annualStats?.conclusions.length ?? 0) === 0"
          class="mt-3 text-[10px] text-[#8b9aa9]"
          data-testid="annual-conclusion-empty"
        >
          暂无年度关键结论
        </p>
      </article>

      <article
        id="report-library"
        class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-4"
        data-testid="report-library"
      >
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">年度报告库</h3>
          </div>
          <span class="rounded-sm bg-[#eef5fb] px-1.5 py-0.5 text-[8px] text-[#3e6c8c]">{{ reportCount }} 份</span>
        </div>
        <p v-if="listLoading" class="mt-2 text-[10px] text-[#8b9aa9]" data-testid="report-loading">加载中…</p>
        <p v-else-if="listError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="report-error">{{ listError.message }}</p>
        <p v-else-if="reports.length === 0" class="mt-2 text-[10px] text-[#8b9aa9]" data-testid="report-empty">暂无报告</p>
        <div v-else class="mt-2.5 divide-y divide-[#edf2f6]">
          <div v-for="report in reports" :key="report.id" class="flex items-start gap-2.5 py-2.5" data-testid="report-item">
            <div
              class="grid h-8 w-7 shrink-0 place-items-center rounded-sm"
              :class="report.format === 'PDF' ? 'bg-[#eaf4fc]' : 'bg-[#eef5fb]'"
            >
              <svg
                class="ic text-[16px]"
                :class="report.format === 'PDF' ? 'text-[#256e9f]' : 'text-[#4e6ea3]'"
                aria-hidden="true"
              >
                <use :href="report.format === 'PDF' ? '#i-document-text-bold-duotone' : '#i-chart-square-bold-duotone'" />
              </svg>
            </div>
            <div class="min-w-0 flex-1">
              <button
                class="block w-full truncate text-left text-[9.5px] font-medium text-[#36536a] hover:text-[#1f5f88]"
                type="button"
                data-testid="report-open"
                @click="selectReport(report.id)"
              >
                <span data-testid="report-name">{{ report.reportName }}</span>
              </button>
              <div class="mt-0.5 flex flex-wrap items-center gap-2 text-[8px] text-[#93a1ae]">
                <span>{{ report.format }} · {{ sizeText(report.fileSize) }}</span>
                <span
                  class="rounded-sm px-1"
                  :class="report.status === 'PUBLISHED'
                    ? 'bg-[#eaf7f1] text-[#1a7d5b]'
                    : report.status === 'REVIEWING'
                      ? 'bg-[#fff5e6] text-[#94651e]'
                      : 'bg-[#f0f3f6] text-[#647b8c]'"
                  data-testid="report-status"
                >{{ report.statusLabel }}</span>
              </div>
            </div>
            <button
              class="flex shrink-0 items-center gap-1 text-[8.5px] text-[#6e8598] hover:text-[#215f87] disabled:opacity-60"
              type="button"
              data-testid="report-download"
              :disabled="libraryDownloading !== null"
              @click="downloadLibraryItem(report)"
            >
              <svg class="ic text-[14px]" aria-hidden="true"><use href="#i-download-minimalistic-linear" /></svg>
              下载
            </button>
          </div>
        </div>
        <p v-if="libraryError" class="mt-1 text-[9px] text-[#b91c1c]" data-testid="report-download-error">{{ libraryError }}</p>
        <button
          class="mt-2 flex h-7 w-full items-center justify-center gap-1 rounded border border-[#d1dfea] bg-[#f9fbfd] text-[9px] text-[#346684] hover:bg-[#f2f8fc]"
          type="button"
          data-testid="report-archive-center"
          @click="jumpTo('achievement-ledger')"
        >
          进入报告归档中心
        </button>
      </article>
    </section>

    <section class="mt-4 grid grid-cols-12 gap-4">
      <article
        id="three-year"
        class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-7"
        data-testid="three-year"
      >
        <div class="flex flex-wrap items-center justify-between gap-2">
          <div class="flex items-center gap-2.5">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <div>
              <h3 class="text-[13px] font-semibold text-[#17344f]">近三年专业建设成效</h3>
              <p class="mt-0.5 text-[10px] text-[#8b9aa9]">课程更新、新增实践项目与知识技能点覆盖率</p>
            </div>
          </div>
          <span class="rounded-sm border border-[#dbe7f2] bg-[#f8fbfe] px-2 py-1 text-[9px] text-[#5f7b92]">
            {{ threeYear?.startYear ?? '—' }}—{{ threeYear?.endYear ?? '—' }}
          </span>
        </div>
        <div class="mt-3 flex items-center gap-4 text-[9px] text-[#6b7e91]">
          <span class="flex items-center gap-1"><span class="h-2 w-2 rounded-sm bg-[#1e6b9e]"></span>更新课程</span>
          <span class="flex items-center gap-1"><span class="h-2 w-2 rounded-sm bg-[#3d9989]"></span>新增实践项目</span>
          <span class="flex items-center gap-1"><span class="h-2 w-2 rounded-sm bg-[#b48b4e]"></span>技能点覆盖率</span>
        </div>
        <p v-if="threeYearLoading" class="py-6 text-center text-[11px] text-[#7b8b9c]">加载中…</p>
        <p v-else-if="threeYearError" class="mt-2 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="three-year-error">
          {{ threeYearError.message }}
        </p>
        <template v-else-if="threeYear">
          <svg
            aria-label="近三年课程更新、新增实践项目与技能点覆盖率统计"
            class="mt-1 h-[238px] w-full"
            role="img"
            viewBox="0 0 640 250"
          >
            <g stroke="#e8eef4">
              <line v-for="y in [24, 64, 104, 144, 184, 220]" :key="y" x1="52" x2="620" :y1="y" :y2="y" />
            </g>
            <g fill="#8999a9" font-size="9" text-anchor="end">
              <text v-for="y in [24, 64, 104, 144, 184, 220]" :key="`tick-${y}`" x="42" :y="y + 3">
                {{ Math.round((chart.maxValue * (220 - y)) / 196) }}
              </text>
            </g>
            <g v-for="(group, index) in chart.groups" :key="group.year" data-testid="three-year-row">
              <rect
                :x="group.xUpdated"
                :y="group.yUpdated"
                :width="group.barWidth"
                :height="group.hUpdated"
                rx="2"
                :fill="['#b8d1e2', '#7caac7', '#1e6b9e'][index % 3]"
              />
              <rect
                :x="group.xPractice"
                :y="group.yPractice"
                :width="group.barWidth"
                :height="group.hPractice"
                rx="2"
                :fill="['#8fbdaf', '#67a99d', '#3d9989'][index % 3]"
              />
              <text
                :x="group.xUpdated + group.barWidth / 2"
                :y="group.yUpdated - 6"
                fill="#536f85"
                font-size="8.5"
                text-anchor="middle"
              >
                {{ group.updated }}
              </text>
              <text
                :x="group.xPractice + group.barWidth / 2"
                :y="group.yPractice - 6"
                fill="#536f85"
                font-size="8.5"
                text-anchor="middle"
              >
                {{ group.practice }}
              </text>
              <text :x="group.center" y="239" fill="#7b8fa2" font-size="9" text-anchor="middle">{{ group.year }} 年</text>
            </g>
            <path
              v-if="chart.linePoints"
              :d="`M ${chart.linePoints.replace(/ /g, ' L ')}`"
              fill="none"
              stroke="#b48b4e"
              stroke-dasharray="4 3"
              stroke-width="1.5"
            />
            <g>
              <circle
                v-for="group in chart.groups.filter((item) => item.pointY !== null)"
                :key="`point-${group.year}`"
                :cx="group.center"
                :cy="group.pointY ?? 0"
                r="2.5"
                fill="#b48b4e"
              />
            </g>
          </svg>
          <div class="grid grid-cols-3 gap-2 border-t border-[#edf2f6] pt-2.5" data-testid="three-year-total">
            <div class="text-center">
              <div class="text-[8px] text-[#8998a7]">更新课程累计</div>
              <div class="num mt-0.5 text-[13px] font-semibold text-[#24465e]">{{ threeYear.totals.updatedCourseCount }} 门</div>
            </div>
            <div class="text-center">
              <div class="text-[8px] text-[#8998a7]">实践项目累计</div>
              <div class="num mt-0.5 text-[13px] font-semibold text-[#24465e]">{{ threeYear.totals.newPracticeProjectCount }} 个</div>
            </div>
            <div class="text-center">
              <div class="text-[8px] text-[#8998a7]">技能点覆盖率</div>
              <div class="num mt-0.5 text-[13px] font-semibold text-[#16815b]">{{ percentText(threeYear.totals.skillPointCoveragePercent) }}</div>
            </div>
          </div>
        </template>
      </article>

      <article
        id="report-review"
        class="col-span-12 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)] xl:col-span-5"
        data-testid="report-review"
      >
        <div class="flex items-center justify-between">
          <div class="flex items-center gap-2">
            <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
            <h3 class="text-[13px] font-semibold text-[#17344f]">评审与发布</h3>
          </div>
          <span
            class="rounded-sm px-2 py-1 text-[8px]"
            :class="heroReport?.status === 'PUBLISHED'
              ? 'bg-[#eaf7f1] text-[#1a7d5b]'
              : 'bg-[#fff8e8] text-[#96661e]'"
          >
            {{ heroReport?.statusLabel ?? '待评审' }}
          </span>
        </div>
        <p v-if="reviewProgress" class="mt-1.5 text-[8px] text-[#93a1ae]">
          外部专家人数：{{ countText(reviewProgress.expertCount) }} · 意见截止 {{ reviewProgress.opinionDeadline ?? '未设置' }}
          · 评审人{{ reviewProgress.viewed ? '已查看' : '未查看' }}
        </p>
        <div v-if="reviewProgress && reviewProgress.stages.length > 0" class="mt-3 space-y-3">
          <div
            v-for="(stage, index) in reviewProgress.stages"
            :key="stage.reportReviewStage"
            class="flex items-start gap-2.5"
            data-testid="review-stage"
          >
            <span
              class="mt-0.5 grid h-5 w-5 shrink-0 place-items-center rounded-full"
              :class="isReviewDone(stage.reviewStatus)
                ? 'bg-[#eaf7f1] text-[#218467]'
                : stage.reviewStatus === '已驳回'
                  ? 'bg-[#fdecec] text-[#b33a3a]'
                  : stage.reviewStatus === '进行中'
                    ? 'border-2 border-[#d1a24a] bg-[#fffaf1] text-[9px] font-semibold text-[#98681f]'
                    : 'border border-[#d2dee8] bg-[#f8fafb] text-[9px] text-[#8a99a7]'"
            >
              <svg v-if="isReviewDone(stage.reviewStatus)" class="ic text-[10px]" aria-hidden="true"><use href="#i-check-bold" /></svg>
              <template v-else>{{ index + 1 }}</template>
            </span>
            <div class="flex-1">
              <div class="flex items-center justify-between">
                <span class="text-[9.5px] font-medium text-[#3b566b]">{{ stage.reportReviewStage }}</span>
                <span
                  class="text-[8px]"
                  :class="isReviewDone(stage.reviewStatus)
                    ? 'text-[#1a7d5b]'
                    : stage.reviewStatus === '已驳回'
                      ? 'text-[#b33a3a]'
                      : stage.reviewStatus === '进行中'
                        ? 'text-[#98681f]'
                        : 'text-[#9aa7b4]'"
                >
                  {{ stage.reviewStatus }}
                </span>
              </div>
              <div class="mt-0.5 text-[8px] text-[#93a1ae]">{{ stage.reviewTime ?? '—' }} · {{ stage.reviewer ?? '—' }}</div>
              <p v-if="stage.opinion" class="mt-0.5 text-[8px] leading-4 text-[#7b8b9c]" data-testid="report-review-opinion">
                意见：{{ stage.opinion }}
              </p>
              <div v-if="stage.reviewStatus === '进行中'" class="mt-1.5 h-1 overflow-hidden rounded-full bg-[#edf2f6]">
                <div class="h-full w-[66%] rounded-full bg-[#c6933c]"></div>
              </div>
              <div
                v-if="canReviewStage(index) && index === currentReviewStageIndex"
                class="mt-1.5 flex items-center gap-2"
                data-testid="report-review-actions"
              >
                <button
                  class="rounded border border-[#bfe3d4] bg-[#f2fbf7] px-2 py-0.5 text-[8px] font-medium text-[#177f59] hover:bg-[#e5f6ef]"
                  type="button"
                  data-testid="report-review-approve"
                  @click="openReportReview(stage, 'APPROVE')"
                >
                  通过
                </button>
                <button
                  class="rounded border border-[#f0d0d0] bg-[#fdf3f3] px-2 py-0.5 text-[8px] font-medium text-[#b33a3a] hover:bg-[#fdecec]"
                  type="button"
                  data-testid="report-review-reject"
                  @click="openReportReview(stage, 'REJECT')"
                >
                  驳回
                </button>
              </div>
            </div>
          </div>
        </div>
        <div v-else class="mt-3">
          <p class="text-[10px] text-[#8b9aa9]" data-testid="review-empty">暂无评审进度信息</p>
          <button
            v-if="detail && canReviewStage(0)"
            class="mt-2 rounded border border-[#cfdfea] px-2.5 py-1 text-[9px] text-[#236a9b] hover:bg-[#f6fafc] disabled:opacity-60"
            type="button"
            data-testid="report-review-initiate"
            :disabled="reviewInitiating"
            @click="startReportReview"
          >
            {{ reviewInitiating ? '发起中…' : '发起评审' }}
          </button>
          <p v-if="reviewInitError" class="mt-1.5 text-[9px] text-[#b91c1c]" data-testid="report-review-initiate-error">
            {{ reviewInitError.message }}
          </p>
        </div>

        <div class="mt-3 border-t border-[#edf2f6] pt-2.5">
          <div class="text-[8.5px] font-medium text-[#3f6078]">专家评审意见</div>
          <div v-if="opinions.length > 0" class="mt-1.5 space-y-1.5">
            <div
              v-for="(item, index) in opinions"
              :key="index"
              class="rounded-sm border border-[#e5edf4] bg-[#f9fbfd] px-2.5 py-1.5"
              data-testid="review-opinion"
            >
              <div class="flex items-center justify-between text-[8.5px]">
                <strong class="font-medium text-[#36536a]">{{ item.expertName }}</strong>
                <span class="text-[#93a1ae]">{{ item.recordedAt }}</span>
              </div>
              <p class="mt-0.5 text-[8.5px] leading-4 text-[#6f8394]">{{ item.opinionText }}</p>
            </div>
          </div>
          <p v-else class="mt-1.5 text-[9px] text-[#93a1af]" data-testid="review-opinion-empty">暂无评审意见</p>
          <form v-if="canComment" class="mt-2 space-y-1.5" @submit.prevent="submitOpinion">
            <label class="block text-[9px] font-medium text-[#536b7e]">
              专家姓名
              <input
                v-model="opinion.expertName"
                class="mt-1 h-7 w-full rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
                data-testid="opinion-expert"
              />
            </label>
            <label class="block text-[9px] font-medium text-[#536b7e]">
              评审意见
              <textarea
                v-model="opinion.opinionText"
                class="mt-1 w-full rounded border border-[#d7e2ec] bg-white px-2 py-1.5 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
                data-testid="opinion-text"
                rows="2"
              />
            </label>
            <p v-if="opinionFormError" class="text-[9px] text-[#b91c1c]" data-testid="opinion-form-error">{{ opinionFormError }}</p>
            <p v-if="opinionError" class="text-[9px] text-[#b91c1c]" data-testid="opinion-error">{{ opinionError.message }}</p>
            <button
              class="flex h-7 items-center gap-1.5 rounded bg-[#0f5b96] px-3 text-[9px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
              type="submit"
              data-testid="opinion-submit"
              :disabled="opinionSaving"
            >
              提交意见
            </button>
          </form>
        </div>
      </article>
    </section>

    <section
      class="mt-4 overflow-hidden rounded-md border border-[#dbe5ef] bg-white shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
      data-testid="achievement-ledger"
    >
      <div class="flex flex-wrap items-center justify-between gap-2 border-b border-[#edf2f7] px-4 py-3.5">
        <div>
          <h3 class="text-[13px] font-semibold text-[#17344f]">年度建设成果台账</h3>
          <p class="mt-0.5 text-[10px] text-[#8b9aa9]">面向专业建设、课程更新、技能点与实践项目汇总</p>
        </div>
        <div class="flex items-center gap-2">
          <button
            class="rounded border border-[#d6e2ec] px-2.5 py-1.5 text-[9px] text-[#315c7f] hover:bg-[#f7fafc] disabled:cursor-not-allowed disabled:opacity-50"
            type="button"
            disabled
            title="本期未开放（C-18）"
          >
            导出成果台账
          </button>
          <button
            class="flex items-center gap-1 rounded bg-[#eef6fc] px-2.5 py-1.5 text-[9px] text-[#22638e] hover:bg-[#e2f0fa]"
            type="button"
            @click="router.push('/suggestions')"
          >
            查看年度建议<svg class="ic text-[11px]" aria-hidden="true"><use href="#i-alt-arrow-right-linear" /></svg>
          </button>
        </div>
      </div>
      <p v-if="achievementLoading" class="px-4 py-6 text-center text-[11px] text-[#7b8b9c]">加载中…</p>
      <p v-else-if="achievementError" class="mx-4 my-3 rounded-md border border-[#f0c8bf] bg-[#fff4f1] px-3 py-2 text-[11px] text-[#b91c1c]" data-testid="achievement-error">
        {{ achievementError.message }}
      </p>
      <p v-else-if="achievements.length === 0" class="px-4 py-6 text-center text-[11px] text-[#7b8b9c]" data-testid="achievement-empty">暂无成果台账数据</p>
      <template v-else>
        <div class="overflow-x-auto">
          <table class="w-full min-w-[920px] border-collapse text-left">
            <thead class="bg-[#f7f9fb] text-[9px] text-[#718396]">
              <tr>
                <th class="px-4 py-2.5 font-medium">成果类别</th>
                <th class="px-3 py-2.5 font-medium">成果名称</th>
                <th class="px-3 py-2.5 text-right font-medium">本年完成</th>
                <th class="px-3 py-2.5 text-right font-medium">累计成果</th>
                <th class="px-3 py-2.5 font-medium">责任单位</th>
                <th class="px-3 py-2.5 font-medium">完成进度</th>
                <th class="px-4 py-2.5 font-medium">状态</th>
              </tr>
            </thead>
            <tbody class="divide-y divide-[#edf2f6] text-[9.5px] text-[#455b6f]">
              <tr v-for="item in achievements" :key="item.category + item.achievementName" class="hover:bg-[#fafcfe]" data-testid="achievement-row">
                <td class="px-4 py-2.5">
                  <span
                    class="rounded-sm px-1.5 py-0.5 text-[8px]"
                    :class="{
                      'bg-[#eef5fb] text-[#34668a]': item.category === '专业方向',
                      'bg-[#f1f0fa] text-[#5a5ca5]': item.category === '课程内容',
                      'bg-[#f4fbf7] text-[#28755b]': item.category === '知识技能点',
                      'bg-[#fff7e8] text-[#926a2b]': item.category === '实践项目',
                      'bg-[#f7f2e9] text-[#8a682f]': item.category === '教学资源'
                    }"
                  >
                    {{ item.categoryLabel }}
                  </span>
                </td>
                <td class="px-3 py-2.5 font-medium text-[#27465d]">{{ item.achievementName }}</td>
                <td class="num px-3 py-2.5 text-right">{{ countText(item.yearlyCompleted) }}</td>
                <td class="num px-3 py-2.5 text-right">{{ countText(item.cumulative) }}</td>
                <td class="px-3 py-2.5">{{ item.responsibleOrg ?? '—' }}</td>
                <td class="px-3 py-2.5">
                  <div class="flex items-center gap-2">
                    <div class="h-1.5 w-[70px] overflow-hidden rounded-full bg-[#edf1f5]">
                      <div
                        class="h-full rounded-full"
                        :class="(item.progressPct ?? 0) >= 100
                          ? 'bg-[#2b8d6e]'
                          : (item.progressPct ?? 0) >= 80
                            ? 'bg-[#3d86ad]'
                            : 'bg-[#b68842]'"
                        :style="{ width: `${item.progressPct ?? 0}%` }"
                      ></div>
                    </div>
                    <span class="num text-[8px]">{{ percentText(item.progressPct) }}</span>
                  </div>
                </td>
                <td class="px-4 py-2.5">
                  <span
                    class="rounded-sm border px-1.5 py-0.5 text-[8px]"
                    :class="item.achStatus === '已完成'
                      ? 'border-[#cfe3d9] bg-[#f2fbf7] text-[#177f59]'
                      : item.achStatus === '进行中'
                        ? 'border-[#f0ddb8] bg-[#fff9ed] text-[#96661e]'
                        : 'border-[#e2e9ef] bg-[#f0f3f6] text-[#647b8c]'"
                  >
                    {{ item.achStatus ?? '—' }}
                  </span>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
        <div class="flex flex-wrap items-center justify-between gap-2 border-t border-[#edf2f7] px-4 py-2 text-[8.5px] text-[#93a1af]">
          <span>成果数据由系统自动汇总导入，状态以最近一次评审结果为准。</span>
          <span>本年成果平均完成度 {{ percentText(ledgerAverage) }}</span>
        </div>
      </template>
    </section>

    <section
      v-if="canCompose"
      class="mt-4 rounded-md border border-[#dbe5ef] bg-white p-4 shadow-[0_1px_2px_rgba(15,40,70,0.03)]"
      data-testid="report-compose"
    >
      <div class="flex items-center gap-2">
        <div class="h-4 w-1 rounded-full bg-[#1b659f]"></div>
        <h3 class="text-[13px] font-semibold text-[#17344f]">报告编制</h3>
      </div>
      <form class="mt-3 grid grid-cols-1 gap-3 sm:grid-cols-2 xl:grid-cols-3" @submit.prevent="submitCompose">
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          报告名称
          <input
            v-model="compose.reportName"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
            data-testid="compose-report-name"
            placeholder="如 2026年度人才需求分析报告"
          />
        </label>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          报告格式
          <select
            v-model="compose.format"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none"
            data-testid="compose-format"
          >
            <option value="PDF">PDF</option>
            <option value="EXCEL">Excel</option>
          </select>
        </label>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          版本
          <select
            v-model="compose.versionTag"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none"
            data-testid="compose-version"
          >
            <option value="BRIEFING">汇报版</option>
            <option value="PUBLIC">脱敏公开版</option>
          </select>
        </label>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          生成方式
          <select
            v-model="compose.sourceType"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none"
            data-testid="compose-source"
          >
            <option value="TEMPLATE">系统模板生成</option>
            <option value="UPLOAD">上传附件归档</option>
          </select>
        </label>
        <label v-if="compose.sourceType === 'TEMPLATE'" class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          模板类型
          <select
            v-model="compose.templateType"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2 text-[10px] text-[#344d62] outline-none"
            data-testid="compose-template"
          >
            <option v-for="option in TEMPLATE_OPTIONS" :key="option.code" :value="option.code">
              {{ option.label }}
            </option>
          </select>
        </label>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          覆盖周期
          <input
            v-model="compose.coverPeriod"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
            data-testid="compose-cover-period"
            placeholder="如 2026年度"
          />
        </label>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e]">
          页数
          <input
            v-model.number="compose.pageCount"
            class="h-8 rounded border border-[#d7e2ec] bg-white px-2.5 text-[10px] text-[#344d62] outline-none"
            data-testid="compose-page-count"
            type="number"
            min="0"
          />
        </label>
        <div class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e] sm:col-span-2 xl:col-span-3">
          <span>关联调整建议（可多选）</span>
          <div
            class="max-h-36 overflow-y-auto rounded border border-[#d7e2ec] bg-[#f9fbfd] px-2.5 py-1.5"
            data-testid="compose-suggestions"
          >
            <p v-if="pendingSuggestions.length === 0" class="py-1 text-[9px] text-[#8b9aa9]">
              暂无可关联的待确认建议
            </p>
            <label
              v-for="item in pendingSuggestions"
              :key="item.id"
              class="flex items-start gap-2 py-1 text-[9px] text-[#4c6579]"
            >
              <input
                v-model="compose.suggestionIds"
                class="mt-0.5 accent-[#0f5b96]"
                type="checkbox"
                :value="item.id"
                :data-testid="`compose-suggestion-${item.id}`"
              />
              <span class="min-w-0 flex-1">
                <span class="font-medium text-[#36536a]">{{ item.adjNo }}</span>
                · {{ item.type }} · {{ item.description }}
              </span>
            </label>
          </div>
          <p v-if="suggestionOptionsError" class="text-[9px] text-[#b91c1c]" data-testid="compose-suggestions-error">
            {{ suggestionOptionsError }}
          </p>
        </div>
        <label class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e] sm:col-span-2 xl:col-span-3">
          简介
          <textarea
            v-model="compose.summary"
            class="w-full rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[10px] text-[#344d62] outline-none placeholder:text-[#a5b1bd]"
            data-testid="compose-summary"
            rows="2"
          />
        </label>
        <label v-if="compose.sourceType === 'UPLOAD'" class="flex flex-col gap-1 text-[10px] font-medium text-[#536b7e] sm:col-span-2 xl:col-span-3">
          报告文件
          <input
            class="text-[10px] text-[#536b7e]"
            data-testid="compose-file"
            type="file"
            @change="onFileChange"
          />
        </label>
        <p v-if="composeError" class="text-[10px] text-[#b91c1c] sm:col-span-2 xl:col-span-3" data-testid="compose-error">{{ composeError }}</p>
        <p v-if="createError" class="text-[10px] text-[#b91c1c] sm:col-span-2 xl:col-span-3" data-testid="compose-server-error">{{ createError.message }}</p>
        <div class="flex justify-end sm:col-span-2 xl:col-span-3">
          <button
            class="flex h-8 items-center gap-1.5 rounded bg-[#0f5b96] px-4 text-[10px] font-medium text-white hover:bg-[#0b4a7a] disabled:opacity-60"
            type="submit"
            data-testid="compose-submit"
            :disabled="creating"
          >
            生成报告
          </button>
        </div>
      </form>
    </section>

    <footer class="mt-5 flex flex-wrap items-center justify-between gap-2 border-t border-[#dde6ef] pt-3 text-[9px] text-[#8b99a7]">
      <span>产业数据库与人才需求预测系统 · 报告与成果</span>
      <span>南京工业职业技术大学计算机与软件学院（人工智能学院） · {{ annualStats?.year ?? currentYear }} 年度</span>
    </footer>

    <div
      v-if="reportReviewTarget"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/45 p-6"
      data-testid="report-review-modal"
      @click.self="closeReportReview"
    >
      <section class="w-full max-w-[440px] overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">
              {{ reportReviewTarget.action === 'APPROVE' ? '通过评审' : '驳回评审' }}
            </h3>
            <p class="mt-0.5 text-[10px] text-[#8a99a7]">{{ reportReviewTarget.stageName }}</p>
          </div>
          <button
            class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
            type="button"
            data-testid="report-review-close"
            @click="closeReportReview"
          >
            <svg class="ic text-[18px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
          </button>
        </div>
        <form class="p-5" data-testid="report-review-form" @submit.prevent="submitReportReviewAction">
          <p
            v-if="reportReviewTarget.action === 'APPROVE' && reportReviewTarget.stageName === '外部专家评审'"
            class="mb-2 rounded-sm bg-[#fff8ea] px-2.5 py-1.5 text-[9px] leading-4 text-[#96661e]"
          >
            外部专家评审阶段需至少录入一条专家意见后方可通过。
          </p>
          <label class="text-[10px] font-medium text-[#536b7e]">
            评审意见
            <span v-if="reportReviewTarget.action === 'REJECT'" class="text-[#b33a3a]">（驳回必填）</span>
          </label>
          <textarea
            v-model="reportReviewOpinion"
            class="mt-1.5 w-full resize-none rounded border border-[#d7e2ec] bg-white px-2.5 py-2 text-[11px] text-[#344d62] outline-none focus:border-[#8fb9d8]"
            rows="4"
            maxlength="500"
            :placeholder="reportReviewTarget.action === 'REJECT' ? '请填写驳回原因' : '可选填写评审意见'"
            data-testid="report-review-opinion-input"
          ></textarea>
          <p v-if="reportReviewFormError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="report-review-error">{{ reportReviewFormError }}</p>
          <div class="mt-4 flex justify-end gap-2">
            <button
              class="h-8 rounded border border-[#d7e2ec] bg-white px-3 text-[11px] text-[#4c6579] hover:bg-[#f6fafc]"
              type="button"
              data-testid="report-review-cancel"
              @click="closeReportReview"
            >
              取消
            </button>
            <button
              class="h-8 rounded bg-[#0d5596] px-3 text-[11px] font-medium text-white hover:bg-[#0a467d] disabled:opacity-60"
              type="submit"
              :disabled="reviewSubmitting"
              data-testid="report-review-submit"
            >
              {{ reviewSubmitting ? '提交中…' : reportReviewTarget.action === 'APPROVE' ? '确认通过' : '确认驳回' }}
            </button>
          </div>
        </form>
      </section>
    </div>

    <div
      v-if="detailOpen && detail"
      class="fixed inset-0 z-50 flex items-center justify-center bg-[#0b2238]/45 p-6"
      data-testid="report-detail"
    >
      <section class="flex max-h-[86vh] w-full max-w-[760px] flex-col overflow-hidden rounded-md border border-[#cbd9e6] bg-white shadow-2xl">
        <div class="flex items-center justify-between border-b border-[#e5edf4] px-5 py-3.5">
          <div>
            <h3 class="text-[14px] font-semibold text-[#17344f]">在线阅读</h3>
            <p class="mt-0.5 text-[9px] text-[#8a99a7]">
              {{ detail.reportCode }} · {{ countText(detail.pageCount) }} 页 · {{ detail.cover.version }}
            </p>
          </div>
          <div class="flex items-center gap-2">
            <button
              class="grid h-7 w-7 place-items-center rounded text-[#7b8b9a] hover:bg-[#f2f6f9]"
              type="button"
              @click="detailOpen = false"
            >
              <svg class="ic text-[19px]" aria-hidden="true"><use href="#i-close-circle-linear" /></svg>
            </button>
          </div>
        </div>
        <div class="content-scroll overflow-y-auto p-5">
          <p v-if="detailLoading" class="py-6 text-center text-[11px] text-[#7b8b9c]">加载中…</p>
          <div class="grid grid-cols-[190px_1fr] gap-4">
            <div class="rounded-sm bg-[#0c3d66] p-4 text-white" data-testid="report-cover">
              <div class="text-[8px] tracking-[0.16em] text-[#8bb7d8]">ANNUAL REPORT · {{ detail.cover.period ?? currentYear }}</div>
              <div class="mt-8 text-[9px] text-[#9fc1d8]">长三角软件和信息技术产业</div>
              <h4 class="mt-2 text-[16px] font-semibold leading-6">{{ detail.cover.title }}</h4>
              <div class="mt-4 h-px w-10 bg-[#6ba7cd]"></div>
              <div class="mt-8 text-[8px] leading-4 text-[#8db4d1]">南京工业职业技术大学<br />计算机与软件学院</div>
            </div>
            <div>
              <div class="text-[10px] font-semibold text-[#2f4e65]">报告目录</div>
              <div class="mt-2 divide-y divide-[#edf2f6] rounded-sm border border-[#e1eaf2]">
                <div
                  v-for="(item, index) in detail.catalog"
                  :key="index"
                  class="flex items-center justify-between px-3 py-2 text-[9px]"
                  data-testid="detail-catalog"
                >
                  <span class="text-[#3d5b72]">{{ String(index + 1).padStart(2, '0') }} {{ item }}</span>
                </div>
              </div>
              <div class="mt-3 rounded-sm bg-[#f7fafc] p-3 text-[8.5px] leading-5 text-[#6f8394]" data-testid="detail-summary">
                <div class="font-medium text-[#39576e]">摘要</div>
                {{ detail.summary ?? '无摘要' }}
              </div>
            </div>
          </div>
          <div class="mt-4 grid grid-cols-3 gap-2.5">
            <div
              v-for="card in detail.metricCards"
              :key="card.label"
              class="rounded-sm border border-[#e1eaf2] bg-[#f9fbfd] p-3"
              data-testid="detail-metric-card"
            >
              <div class="text-[8px] text-[#8797a6]">{{ card.label }}</div>
              <div class="num mt-1 text-[15px] font-semibold text-[#26455d]">{{ card.value }}</div>
            </div>
          </div>
          <div class="mt-4">
            <ExportActions :handler="exportReport" :filename-base="detail.reportCode" />
          </div>
        </div>
      </section>
    </div>
    <p v-if="detailError" class="mt-2 text-[10px] text-[#b91c1c]" data-testid="detail-error">{{ detailError.message }}</p>
  </div>
</template>
