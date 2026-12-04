<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { storeToRefs } from 'pinia'
import { useRouter } from 'vue-router'
import ExportActions from '../components/ExportActions.vue'
import { downloadReportExport, type ExportFormat } from '../api/exports'
import {
  type ReportFormat,
  type ReportSourceType,
  type ReportTemplateType,
  type ReportVersionTag
} from '../api/reports'
import { ROLES } from '../composables/usePermission'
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
  filter,
  reports,
  listLoading,
  listError,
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
  opinionSaving,
  opinionError,
  creating,
  createError
} = storeToRefs(store)

const currentYear = new Date().getFullYear()

const STATUS_OPTIONS = [
  { code: '', label: '全部状态' },
  { code: 'PUBLISHED', label: '已发布' },
  { code: 'REVIEWING', label: '评审中' },
  { code: 'ARCHIVED', label: '已存档' }
]

const TEMPLATE_OPTIONS: Array<{ code: ReportTemplateType; label: string }> = [
  { code: 'ANNUAL', label: '年度汇总报告' },
  { code: 'QUARTER_ANALYSIS', label: '季度岗位与技能热度分析报告' },
  { code: 'SUGGESTION', label: '专业动态调整建议报告' },
  { code: 'WHITEPAPER', label: '课程体系与技能图谱白皮书' }
]

const TABS = [
  { label: '成果输出', anchor: 'report-card' },
  { label: '汇报报告', anchor: 'annual-stats' },
  { label: '年度建设', anchor: 'annual-conclusions' },
  { label: '建设成效', anchor: 'three-year' },
  { label: '评审留痕', anchor: 'report-review' }
]
const activeTab = ref('汇报报告')

/** 仅数据分析员可编制报告；其余角色只读。 */
const canCompose = computed(() => auth.user?.role === ROLES.DATA_ANALYST)
/** 审计员只读：不展示专家意见录入。 */
const canComment = computed(() => auth.user?.role !== ROLES.AUDITOR)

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
  fileContentBase64: ''
})
const composeError = ref('')

const opinion = reactive({ expertName: '', opinionText: '' })
const opinionFormError = ref('')

/** 近三年分组柱状图 + 目标达成率折线的几何数据。 */
const chart = computed(() => {
  const points = threeYear.value?.years ?? []
  const left = 48
  const right = 512
  const top = 16
  const bottom = 168
  const height = bottom - top
  const maxCourse = Math.max(...points.map((item) => item.updatedCourseCount ?? 0), 1)
  const maxPractice = Math.max(...points.map((item) => item.newPracticeProjectCount ?? 0), 1)
  /** 两组柱共用同一纵轴刻度，避免不同量纲造成视觉误导。 */
  const maxValue = Math.max(maxCourse, maxPractice)
  if (points.length === 0) {
    return { left, right, top, bottom, groups: [], linePoints: '' }
  }
  const groupWidth = (right - left) / points.length
  const barWidth = 26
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
  return { left, right, top, bottom, groups, linePoints }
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
  activeTab.value = TABS.find((tab) => tab.anchor === anchor)?.label ?? activeTab.value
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
    fileContentBase64: compose.sourceType === 'UPLOAD' ? compose.fileContentBase64 : undefined
  })
  if (created) {
    compose.reportName = ''
    compose.summary = ''
    compose.fileName = ''
    compose.fileContentBase64 = ''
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

async function changeStatus(): Promise<void> {
  await store.loadList()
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
  await store.loadList()
  const first = reports.value[0]
  if (first) {
    await store.loadDetail(first.id)
  }
})
</script>

<template>
  <section class="reports-view">
    <header class="page-head">
      <p class="crumbs">成果输出 / 汇报报告 / 年度建设 / 建设成效 / 评审留痕</p>
      <div class="head-row">
        <div>
          <h2>报告与成果</h2>
          <p class="muted">
            面向校领导与外部评审，汇总产业人才需求分析、专业动态调整建议及年度建设成果。
          </p>
        </div>
        <button
          type="button"
          class="primary"
          data-testid="export-briefing-report"
          :disabled="heroExporting || !heroReport"
          @click="downloadHero"
        >
          {{ heroExporting ? '导出中…' : '导出汇报报告' }}
        </button>
      </div>
      <p v-if="heroExportError" class="error" data-testid="export-briefing-error">{{ heroExportError }}</p>
      <nav class="tabs">
        <button
          v-for="tab in TABS"
          :key="tab.label"
          type="button"
          :class="{ active: activeTab === tab.label }"
          @click="jumpTo(tab.anchor)"
        >
          {{ tab.label }}
        </button>
      </nav>
    </header>

    <section v-if="heroReport" id="report-card" class="hero" data-testid="annual-report-card">
      <div class="hero-cover">
        <div class="cover-top">
          <span>ANNUAL REPORT</span>
          <span>{{ annualStats?.year ?? currentYear }}</span>
        </div>
        <p class="cover-kicker">人才需求与专业建设分析报告</p>
        <h3>{{ heroReport.reportName }}</h3>
        <p class="cover-period">数据周期 {{ heroReport.coverPeriod ?? '—' }}</p>
        <p class="cover-foot">编制日期 {{ dateText(heroReport.createdAt) }}</p>
      </div>
      <div class="hero-body">
        <div class="hero-tags">
          <span class="tag" :class="heroReport.status === 'PUBLISHED' ? 'tag-green' : 'tag-orange'">
            {{ heroReport.statusLabel }}
          </span>
          <span class="tag">{{ heroReport.versionLabel }}</span>
          <span class="muted">报告编号 {{ heroReport.reportCode }}</span>
        </div>
        <h3>{{ heroReport.reportName }}</h3>
        <p class="muted hero-summary">{{ heroReport.summary ?? '暂无摘要' }}</p>
        <div class="hero-meta">
          <div>
            <small>报告页数</small>
            <strong>{{ countText(heroReport.pageCount) }} 页</strong>
          </div>
          <div>
            <small>数据周期</small>
            <strong>{{ heroReport.coverPeriod ?? '—' }}</strong>
          </div>
          <div>
            <small>生成时间</small>
            <strong>{{ dateText(heroReport.createdAt) }}</strong>
          </div>
          <div>
            <small>评审状态</small>
            <strong>{{ heroReport.statusLabel }}</strong>
          </div>
        </div>
        <div class="hero-actions">
          <button type="button" data-testid="hero-read" @click="openHero">在线阅读</button>
          <button type="button" data-testid="hero-download" @click="downloadHero">下载 PDF</button>
          <span class="muted">
            外部专家 {{ countText(reviewProgress?.expertCount ?? 0) }} 位已查看
          </span>
        </div>
      </div>
    </section>

    <section id="annual-stats" class="panel" data-testid="annual-stats">
      <p v-if="annualLoading" class="muted" data-testid="annual-loading">加载中…</p>
      <p v-else-if="annualError" class="error" data-testid="annual-error">{{ annualError.message }}</p>
      <div class="stat-grid">
        <article class="stat-card">
          <span class="stat-label">年度汇报报告</span>
          <strong data-testid="annual-report-count">{{ reportCount }} <em>份</em></strong>
          <small class="muted">已发布 {{ publishedCount }} · 评审中 {{ reviewingCount }}</small>
        </article>
        <article class="stat-card">
          <span class="stat-label">调整建议执行率</span>
          <strong data-testid="annual-suggestion-rate">
            {{ percentText(annualStats?.suggestionExecution.percent ?? null) }}
          </strong>
          <small class="muted">
            {{ annualStats?.suggestionExecution.numerator ?? '—' }}/{{
              annualStats?.suggestionExecution.denominator ?? '—'
            }}
            项已执行
          </small>
        </article>
        <article class="stat-card">
          <span class="stat-label">课程更新完成率</span>
          <strong data-testid="annual-course-rate">
            {{ percentText(annualStats?.courseUpdateCompletion.percent ?? null) }}
          </strong>
          <small class="muted">
            {{ annualStats?.courseUpdateCompletion.numerator ?? '—' }}/{{
              annualStats?.courseUpdateCompletion.denominator ?? '—'
            }}
            门课程已完成更新
          </small>
        </article>
        <article class="stat-card">
          <span class="stat-label">实践项目成果</span>
          <strong data-testid="annual-practice">
            {{ countText(annualStats?.practiceProject.yearlyCompleted ?? null) }} <em>个</em>
          </strong>
          <small class="muted">
            累计 {{ countText(annualStats?.practiceProject.cumulative ?? null) }} 个 ·
            <span data-testid="annual-resource">
              资源完备度
              {{ percentText(annualStats?.practiceProject.resourceCompletenessPercent ?? null) }}
            </span>
          </small>
        </article>
      </div>
    </section>

    <div class="two-col">
      <section id="annual-conclusions" class="panel" data-testid="annual-conclusions">
        <header class="panel-head">
          <h3>年度关键结论</h3>
          <button type="button" class="link" @click="goConclusion('/analysis')">全部分析依据</button>
        </header>
        <p class="muted panel-sub">产业需求、技能缺口与专业建设核心判断</p>
        <ul class="conclusion-list">
          <li v-for="(item, index) in annualStats?.conclusions ?? []" :key="index" data-testid="annual-conclusion">
            <span class="conclusion-index">{{ String(index + 1).padStart(2, '0') }}</span>
            <div class="conclusion-main">
              <strong>{{ item.conclusion }}</strong>
              <span class="muted">支撑指标：{{ item.supportMetric }}</span>
              <div class="meter">
                <span :style="{ width: `${metricPercent(item.supportMetric) ?? 0}%` }"></span>
              </div>
            </div>
            <button type="button" data-testid="annual-conclusion-link" @click="goConclusion(item.jumpRef)">
              查看分析依据
            </button>
          </li>
        </ul>
        <p
          v-if="!annualLoading && !annualError && (annualStats?.conclusions.length ?? 0) === 0"
          class="muted"
          data-testid="annual-conclusion-empty"
        >
          暂无年度关键结论
        </p>
      </section>

      <section id="report-library" class="panel" data-testid="report-library">
        <header class="panel-head">
          <h3>年度报告库</h3>
          <span class="muted">{{ reportCount }} 份</span>
        </header>
        <label class="status-filter">
          状态
          <select v-model="filter.status" data-testid="report-status-filter" @change="changeStatus">
            <option v-for="option in STATUS_OPTIONS" :key="option.code" :value="option.code">
              {{ option.label }}
            </option>
          </select>
        </label>
        <p v-if="listLoading" class="muted" data-testid="report-loading">加载中…</p>
        <p v-else-if="listError" class="error" data-testid="report-error">{{ listError.message }}</p>
        <p v-else-if="reports.length === 0" class="muted" data-testid="report-empty">暂无报告</p>
        <ul v-else class="report-list">
          <li v-for="report in reports" :key="report.id" data-testid="report-item">
            <span class="doc-icon" :class="report.format === 'PDF' ? 'doc-pdf' : 'doc-excel'">
              {{ report.format }}
            </span>
            <div class="item-main">
              <strong data-testid="report-name">{{ report.reportName }}</strong>
              <span class="muted">
                {{ report.format }} · {{ sizeText(report.fileSize) }} · 编号 {{ report.reportCode }}
              </span>
            </div>
            <div class="item-side">
              <span class="tag" data-testid="report-status">{{ report.statusLabel }}</span>
              <button type="button" data-testid="report-open" @click="selectReport(report.id)">
                在线阅读
              </button>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <div class="two-col">
      <section id="three-year" class="panel" data-testid="three-year">
        <header class="panel-head">
          <h3>近三年专业建设成效</h3>
          <span class="muted">{{ threeYear?.startYear ?? '—' }}—{{ threeYear?.endYear ?? '—' }}</span>
        </header>
        <p class="muted panel-sub">更新课程数 · 新增实践项目数 · 目标达成率</p>
        <p v-if="threeYearLoading" class="muted">加载中…</p>
        <p v-else-if="threeYearError" class="error" data-testid="three-year-error">{{ threeYearError.message }}</p>
        <template v-else-if="threeYear">
          <div class="legend">
            <span><i class="dot dot-course"></i>更新课程</span>
            <span><i class="dot dot-practice"></i>新增实践项目</span>
            <span><i class="dot dot-rate"></i>目标达成率</span>
          </div>
          <svg class="chart" viewBox="0 0 540 200" role="img" aria-label="近三年专业建设成效柱状图">
            <line
              :x1="chart.left"
              :x2="chart.right"
              :y1="chart.bottom"
              :y2="chart.bottom"
              class="axis"
            />
            <g
              v-for="group in chart.groups"
              :key="group.year"
              data-testid="three-year-row"
            >
              <rect
                :x="group.xUpdated"
                :y="group.yUpdated"
                :width="group.barWidth"
                :height="group.hUpdated"
                rx="3"
                class="bar-course"
              />
              <rect
                :x="group.xPractice"
                :y="group.yPractice"
                :width="group.barWidth"
                :height="group.hPractice"
                rx="3"
                class="bar-practice"
              />
              <text :x="group.xUpdated + group.barWidth / 2" :y="group.yUpdated - 4" class="bar-value">
                {{ group.updated }}
              </text>
              <text :x="group.xPractice + group.barWidth / 2" :y="group.yPractice - 4" class="bar-value">
                {{ group.practice }}
              </text>
              <text :x="group.center" :y="chart.bottom + 18" class="axis-label">{{ group.year }}年</text>
            </g>
            <polyline
              v-if="chart.linePoints"
              :points="chart.linePoints"
              class="rate-line"
            />
            <circle
              v-for="group in chart.groups.filter((item) => item.pointY !== null)"
              :key="`point-${group.year}`"
              :cx="group.center"
              :cy="group.pointY ?? 0"
              r="3"
              class="rate-point"
            />
          </svg>
          <div class="chart-total" data-testid="three-year-total">
            <div>
              <span class="muted">更新课程总数</span>
              <strong>{{ threeYear.totals.updatedCourseCount }} 门</strong>
            </div>
            <div>
              <span class="muted">实践项目数</span>
              <strong>{{ threeYear.totals.newPracticeProjectCount }} 个</strong>
            </div>
            <div>
              <span class="muted">目标达成率</span>
              <strong>{{ percentText(threeYear.totals.skillPointCoveragePercent) }}</strong>
            </div>
          </div>
        </template>
      </section>

      <section id="report-review" class="panel" data-testid="report-review">
        <header class="panel-head">
          <h3>评审与发布</h3>
          <span class="tag" :class="heroReport?.status === 'PUBLISHED' ? 'tag-green' : 'tag-orange'">
            {{ heroReport?.statusLabel ?? '待评审' }}
          </span>
        </header>
        <p v-if="reviewProgress" class="muted panel-sub">
          外部专家人数：{{ countText(reviewProgress.expertCount) }} · 意见截止：{{
            reviewProgress.opinionDeadline ?? '未设置'
          }}
          · 评审人查看：{{ reviewProgress.viewed ? '已查看' : '未查看' }}
        </p>
        <ol v-if="reviewProgress && reviewProgress.stages.length > 0" class="review-flow">
          <li v-for="stage in reviewProgress.stages" :key="stage.reportReviewStage" data-testid="review-stage">
            <span class="flow-dot"></span>
            <div class="flow-main">
              <strong>{{ stage.reportReviewStage }}</strong>
              <span class="muted">{{ stage.reviewTime ?? '—' }} · {{ stage.reviewer ?? '—' }}</span>
            </div>
            <span class="tag" :class="stage.reviewStatus === '进行中' ? 'tag-orange' : 'tag-green'">
              {{ stage.reviewStatus }}
            </span>
          </li>
        </ol>
        <p v-else class="muted" data-testid="review-empty">暂无评审进度信息</p>

        <h4>专家评审意见</h4>
        <ul class="opinion-list">
          <li v-for="(item, index) in opinions" :key="index" data-testid="review-opinion">
            <strong>{{ item.expertName }}</strong>
            <span>{{ item.opinionText }}</span>
            <span class="muted">{{ item.recordedAt }}</span>
          </li>
        </ul>
        <p v-if="opinions.length === 0" class="muted" data-testid="review-opinion-empty">暂无评审意见</p>
        <form v-if="canComment" class="opinion-form" @submit.prevent="submitOpinion">
          <label>
            专家姓名
            <input v-model="opinion.expertName" data-testid="opinion-expert" />
          </label>
          <label class="wide">
            评审意见
            <textarea v-model="opinion.opinionText" data-testid="opinion-text" rows="2" />
          </label>
          <p v-if="opinionFormError" class="error" data-testid="opinion-form-error">{{ opinionFormError }}</p>
          <p v-if="opinionError" class="error" data-testid="opinion-error">{{ opinionError.message }}</p>
          <button type="submit" data-testid="opinion-submit" :disabled="opinionSaving">提交意见</button>
        </form>
      </section>
    </div>

    <section class="panel" data-testid="achievement-ledger">
      <header class="panel-head">
        <div>
          <h3>年度建设成果台账</h3>
          <p class="muted panel-sub">面向专业建设、课程更新、技能点与实训项目汇总</p>
        </div>
        <div class="head-actions">
          <button type="button" disabled title="本期未开放（C-18）">导出成果台账</button>
          <button type="button" @click="router.push('/suggestions')">查看年度建议</button>
        </div>
      </header>
      <p v-if="achievementLoading" class="muted">加载中…</p>
      <p v-else-if="achievementError" class="error" data-testid="achievement-error">{{ achievementError.message }}</p>
      <p v-else-if="achievements.length === 0" class="muted" data-testid="achievement-empty">暂无成果台账数据</p>
      <template v-else>
        <table class="data-table">
          <thead>
            <tr>
              <th>成果类型</th>
              <th>成果名称</th>
              <th>本年完成</th>
              <th>累计成果</th>
              <th>责任单位</th>
              <th>完成进度</th>
              <th>状态</th>
            </tr>
          </thead>
          <tbody>
            <tr
              v-for="item in achievements"
              :key="item.category + item.achievementName"
              data-testid="achievement-row"
            >
              <td>{{ item.categoryLabel }}</td>
              <td>{{ item.achievementName }}</td>
              <td>{{ countText(item.yearlyCompleted) }}</td>
              <td>{{ countText(item.cumulative) }}</td>
              <td>{{ item.responsibleOrg ?? '—' }}</td>
              <td>
                <div class="progress-cell">
                  <div class="progress-track">
                    <span :style="{ width: `${item.progressPct ?? 0}%` }"></span>
                  </div>
                  <span>{{ percentText(item.progressPct) }}</span>
                </div>
              </td>
              <td>{{ item.achStatus ?? '—' }}</td>
            </tr>
          </tbody>
        </table>
        <footer class="ledger-foot">
          <span class="muted">成果数据由系统自动汇总导入，状态以最近一次评审结果为准。</span>
          <span class="muted">
            本年成果平均完成度 {{ percentText(ledgerAverage) }}
          </span>
        </footer>
      </template>
    </section>

    <section v-if="canCompose" class="panel" data-testid="report-compose">
      <h3>报告编制</h3>
      <form class="form-grid" @submit.prevent="submitCompose">
        <label>
          报告名称
          <input v-model="compose.reportName" data-testid="compose-report-name" placeholder="如 2026年度人才需求分析报告" />
        </label>
        <label>
          报告格式
          <select v-model="compose.format" data-testid="compose-format">
            <option value="PDF">PDF</option>
            <option value="EXCEL">Excel</option>
          </select>
        </label>
        <label>
          版本
          <select v-model="compose.versionTag" data-testid="compose-version">
            <option value="BRIEFING">汇报版</option>
            <option value="PUBLIC">脱敏公开版</option>
          </select>
        </label>
        <label>
          生成方式
          <select v-model="compose.sourceType" data-testid="compose-source">
            <option value="TEMPLATE">系统模板生成</option>
            <option value="UPLOAD">上传附件归档</option>
          </select>
        </label>
        <label v-if="compose.sourceType === 'TEMPLATE'">
          模板类型
          <select v-model="compose.templateType" data-testid="compose-template">
            <option v-for="option in TEMPLATE_OPTIONS" :key="option.code" :value="option.code">
              {{ option.label }}
            </option>
          </select>
        </label>
        <label>
          覆盖周期
          <input v-model="compose.coverPeriod" data-testid="compose-cover-period" placeholder="如 2026年度" />
        </label>
        <label>
          页数
          <input v-model.number="compose.pageCount" data-testid="compose-page-count" type="number" min="0" />
        </label>
        <label class="wide">
          简介
          <textarea v-model="compose.summary" data-testid="compose-summary" rows="2" />
        </label>
        <label v-if="compose.sourceType === 'UPLOAD'" class="wide">
          报告文件
          <input data-testid="compose-file" type="file" @change="onFileChange" />
        </label>
        <p v-if="composeError" class="error" data-testid="compose-error">{{ composeError }}</p>
        <p v-if="createError" class="error" data-testid="compose-server-error">{{ createError.message }}</p>
        <div class="actions">
          <button type="submit" data-testid="compose-submit" :disabled="creating">生成报告</button>
        </div>
      </form>
    </section>

    <div v-if="detailOpen && detail" class="modal-mask" data-testid="report-detail">
      <section class="modal">
        <header class="panel-head">
          <h3>在线阅读</h3>
          <button type="button" class="link" @click="detailOpen = false">关闭</button>
        </header>
        <p v-if="detailLoading" class="muted">加载中…</p>
        <div class="cover" data-testid="report-cover">
          <h4>{{ detail.cover.title }}</h4>
          <p class="muted">{{ detail.cover.period ?? '无覆盖周期' }} · {{ detail.cover.version }}</p>
        </div>
        <p data-testid="detail-summary">{{ detail.summary ?? '无摘要' }}</p>
        <h4>目录</h4>
        <ol class="catalog">
          <li v-for="(item, index) in detail.catalog" :key="index" data-testid="detail-catalog">{{ item }}</li>
        </ol>
        <div class="metric-grid">
          <div v-for="card in detail.metricCards" :key="card.label" class="metric" data-testid="detail-metric-card">
            <span>{{ card.label }}</span>
            <strong>{{ card.value }}</strong>
          </div>
        </div>
        <ExportActions :handler="exportReport" :filename-base="detail.reportCode" />
      </section>
    </div>
    <p v-if="detailError" class="error" data-testid="detail-error">{{ detailError.message }}</p>
  </section>
</template>

<style scoped>
.reports-view {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.page-head {
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
}

.crumbs {
  margin: 0 0 8px;
  color: #6b7280;
  font-size: 12px;
}

.head-row {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.head-row h2 {
  margin: 0 0 4px;
}

.head-row p {
  margin: 0;
}

.primary {
  background: #0b2a4a;
  color: #fff;
  border: 1px solid #0b2a4a;
}

.tabs {
  display: flex;
  gap: 20px;
  margin-top: 12px;
  border-top: 1px solid #eef0f3;
  padding-top: 10px;
}

.tabs button {
  background: transparent;
  border: none;
  padding: 4px 0;
  color: #4b5563;
  cursor: pointer;
  border-bottom: 2px solid transparent;
}

.tabs button.active {
  color: #0b2a4a;
  font-weight: 600;
  border-bottom-color: #0b2a4a;
}

.hero {
  display: grid;
  grid-template-columns: 330px minmax(0, 1fr);
  border: 1px solid #e5e7eb;
  border-radius: 10px;
  overflow: hidden;
  background: #fff;
}

.hero-cover {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 24px;
  background: linear-gradient(145deg, #0b2a4a 0%, #123f6b 100%);
  color: #fff;
}

.cover-top {
  display: flex;
  justify-content: space-between;
  color: #bfdbfe;
  font-size: 12px;
  letter-spacing: 1px;
}

.cover-kicker {
  margin: 20px 0 0;
  color: #dbeafe;
  font-size: 13px;
}

.hero-cover h3 {
  margin: 0;
  font-size: 22px;
  line-height: 1.4;
}

.cover-period,
.cover-foot {
  margin: 0;
  color: #bfdbfe;
  font-size: 12px;
}

.cover-foot {
  margin-top: auto;
}

.hero-body {
  padding: 20px 24px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.hero-tags,
.hero-actions {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
}

.hero-body h3 {
  margin: 0;
}

.hero-summary {
  margin: 0;
}

.hero-meta {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 10px;
  padding: 12px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
  background: #f9fafb;
}

.hero-meta div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.hero-meta small {
  color: #6b7280;
}

.panel {
  padding: 16px;
  border: 1px solid #e5e7eb;
  border-radius: 8px;
  background: #fff;
  color: #111827;
}

.panel-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 12px;
}

.panel-head h3 {
  margin: 0;
}

.panel-sub {
  margin: 4px 0 10px;
  font-size: 12px;
}

.stat-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.stat-card {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 14px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
  background: #fff;
}

.stat-label {
  color: #4b5563;
  font-size: 13px;
}

.stat-card strong {
  font-size: 26px;
  color: #0b2a4a;
}

.stat-card em {
  font-size: 12px;
  font-style: normal;
  color: #6b7280;
}

.two-col {
  display: grid;
  grid-template-columns: minmax(0, 1.45fr) minmax(0, 1fr);
  gap: 16px;
  align-items: start;
}

.conclusion-list,
.opinion-list,
.report-list,
.review-flow {
  list-style: none;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.conclusion-list li {
  display: flex;
  gap: 12px;
  align-items: flex-start;
  padding: 10px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
}

.conclusion-index {
  min-width: 26px;
  height: 26px;
  border-radius: 50%;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 12px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.conclusion-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.meter {
  height: 5px;
  border-radius: 3px;
  background: #eef2f7;
  overflow: hidden;
}

.meter span {
  display: block;
  height: 100%;
  background: #1d4ed8;
}

.status-filter {
  display: flex;
  gap: 6px;
  align-items: center;
  margin: 8px 0;
  font-size: 12px;
  color: #6b7280;
}

.report-list li {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 10px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
}

.doc-icon {
  min-width: 40px;
  height: 48px;
  border-radius: 6px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 11px;
  font-weight: 600;
  color: #fff;
}

.doc-pdf {
  background: #1d4ed8;
}

.doc-excel {
  background: #047857;
}

.item-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.item-side {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 6px;
}

.legend {
  display: flex;
  gap: 16px;
  font-size: 12px;
  color: #6b7280;
  margin-bottom: 6px;
}

.dot {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 50%;
  margin-right: 5px;
}

.dot-course {
  background: #1d4ed8;
}

.dot-practice {
  background: #93c5fd;
}

.dot-rate {
  background: #f59e0b;
}

.chart {
  width: 100%;
  height: auto;
}

.axis {
  stroke: #e5e7eb;
}

.axis-label,
.bar-value {
  font-size: 10px;
  fill: #6b7280;
  text-anchor: middle;
}

.bar-course {
  fill: #1d4ed8;
}

.bar-practice {
  fill: #93c5fd;
}

.rate-line {
  fill: none;
  stroke: #f59e0b;
  stroke-width: 2;
  stroke-dasharray: 5 4;
}

.rate-point {
  fill: #f59e0b;
}

.chart-total {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
  padding-top: 10px;
  border-top: 1px solid #eef0f3;
}

.chart-total div {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.chart-total strong {
  color: #0b2a4a;
  font-size: 18px;
}

.review-flow li {
  display: flex;
  gap: 10px;
  align-items: center;
  padding: 8px 10px;
  border: 1px solid #eef0f3;
  border-radius: 8px;
}

.flow-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #1d4ed8;
}

.flow-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.opinion-list {
  margin-top: 10px;
}

.opinion-list li {
  display: flex;
  gap: 10px;
  align-items: center;
  flex-wrap: wrap;
  padding: 8px;
  border: 1px solid #eef0f3;
  border-radius: 6px;
}

.opinion-form,
.form-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
  margin-top: 12px;
}

.opinion-form label,
.form-grid label {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.opinion-form .wide,
.form-grid .wide,
.actions {
  grid-column: 1 / -1;
}

.metric-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(160px, 1fr));
  gap: 12px;
  margin: 12px 0;
}

.metric {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px;
  border: 1px solid #eef0f3;
  border-radius: 6px;
}

.cover {
  padding: 16px;
  border-radius: 8px;
  background: #f9fafb;
  margin: 12px 0;
}

.cover h4 {
  margin: 0 0 4px;
}

.catalog {
  margin: 4px 0 12px;
  padding-left: 20px;
}

.data-table {
  width: 100%;
  border-collapse: collapse;
}

.data-table th,
.data-table td {
  border-bottom: 1px solid #eef0f3;
  padding: 8px;
  text-align: left;
}

.head-actions {
  display: flex;
  gap: 8px;
}

.head-actions button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.progress-cell {
  display: flex;
  gap: 8px;
  align-items: center;
  min-width: 120px;
}

.progress-track {
  flex: 1;
  height: 5px;
  border-radius: 3px;
  background: #eef2f7;
  overflow: hidden;
}

.progress-track span {
  display: block;
  height: 100%;
  background: #1d4ed8;
}

.ledger-foot {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
  margin-top: 10px;
  font-size: 12px;
}

.tag {
  padding: 2px 8px;
  border-radius: 10px;
  background: #eff6ff;
  color: #1d4ed8;
  font-size: 12px;
}

.tag-green {
  background: #ecfdf5;
  color: #047857;
}

.tag-orange {
  background: #fff7ed;
  color: #c2410c;
}

.link {
  background: transparent;
  border: none;
  color: #1d4ed8;
  cursor: pointer;
  padding: 0;
}

.muted {
  color: #6b7280;
}

.error {
  color: #b91c1c;
}

.modal-mask {
  position: fixed;
  inset: 0;
  background: rgba(17, 24, 39, 0.45);
  display: flex;
  align-items: center;
  justify-content: center;
  padding: 24px;
  z-index: 40;
}

.modal {
  width: min(760px, 100%);
  max-height: 86vh;
  overflow: auto;
  background: #fff;
  border-radius: 10px;
  padding: 16px;
}

@media (max-width: 1100px) {
  .hero {
    grid-template-columns: 1fr;
  }

  .stat-grid,
  .hero-meta {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .two-col {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .stat-grid,
  .hero-meta,
  .chart-total {
    grid-template-columns: 1fr;
  }
}
</style>
